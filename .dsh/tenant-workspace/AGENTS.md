# 客户工作区

这里只有这家客户自己的文件。不是服务器目录，也没有延伟源码。

企业账号从工作台点进即已认证。口以这台机器环境变量为准，不要改成开发机端口。

问「能连延伟吗」只打：

```bash
curl -sS -m 3 "$GOOCI_YANWEI_API_URL/api/mod/manifest"
```

查数走 `$GOOCI_YANWEI_API_URL/api/mod/invoke`。不要离开本工作区。
