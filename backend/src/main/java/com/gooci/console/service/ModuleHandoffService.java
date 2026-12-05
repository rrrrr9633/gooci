package com.gooci.console.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gooci.console.common.BusinessException;
import com.gooci.console.common.YanweiApps;
import com.gooci.console.domain.SysUser;
import com.gooci.console.mapper.SysUserMapper;
import com.gooci.console.security.LoginUserHolder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 工作台砖块跳延伟：签发短票。延伟核票后当操作人，不在延伟建登录号。
 */
@Service
public class ModuleHandoffService {

    private final SysUserMapper sysUserMapper;
    private final ObjectMapper mapper;
    private final String origin;
    private final String secret;

    public ModuleHandoffService(
            SysUserMapper sysUserMapper,
            ObjectMapper mapper,
            @Value("${gooci.yanwei-base-url:}") String origin,
            @Value("${gooci.yanwei-launch-secret:}") String secret) {
        this.sysUserMapper = sysUserMapper;
        this.mapper = mapper;
        this.origin = YanweiApps.origin(origin);
        this.secret = secret == null ? "" : secret.trim();
    }

    public record Launch(String href, String entry) {
    }

    public Launch issue(String appCode) {
        String entry = YanweiApps.entryOf(appCode);
        if (entry == null) throw new BusinessException("不是延伟入口");
        if (origin.isBlank()) throw new BusinessException("未配置延伟地址");
        return new Launch(origin + "/?entry=" + entry + "&handoff=" + ticket(appCode), entry);
    }

    /** 给模块总线带头，不拼浏览器地址。 */
    public String ticket(String appCode) {
        String entry = YanweiApps.entryOf(appCode);
        if (entry == null) throw new BusinessException("不是延伟入口");
        if (secret.isBlank()) throw new BusinessException("未配置跳转密钥");
        String userId = LoginUserHolder.getUserId();
        if (LoginUserHolder.ops() || userId == null || userId.isBlank()) {
            throw new BusinessException("请用企业账号从工作台进入");
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) throw new BusinessException("账号不存在");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("uid", user.getId());
        payload.put("name", nz(user.getDisplayName(), "未命名"));
        payload.put("mobile", nz(user.getMobile(), ""));
        payload.put("title", first(user.getJobName(), user.getRoleName(), "员工"));
        payload.put("enterId", nz(user.getTsEnterId(), ""));
        payload.put("app", appCode.trim());
        payload.put("entry", entry);
        payload.put("exp", Instant.now().getEpochSecond() + 12 * 3600);
        return sign(payload);
    }

    private String sign(Map<String, Object> payload) {
        try {
            String body = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mapper.writeValueAsBytes(payload));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(body.getBytes(StandardCharsets.US_ASCII)));
            return body + "." + sig;
        } catch (Exception e) {
            throw new BusinessException("签发跳转票失败");
        }
    }

    private String first(String a, String b, String fallback) {
        if (a != null && !a.isBlank()) return a.trim();
        if (b != null && !b.isBlank()) return b.trim();
        return fallback;
    }

    private String nz(String s, String fallback) {
        return s == null || s.isBlank() ? fallback : s.trim();
    }
}
