package com.gooci.console.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gooci.console.security.LoginUserHolder;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AccountLaunchTargetsTest {
    @Test
    void prefersLoopbackAndFallsBackToPublicHttps() {
        String publicTarget = "https://1.1.1.1/";
        MockEnvironment env = new MockEnvironment()
                .withProperty("GOOCI_ACCOUNT_LAUNCH_TARGETS", "{\"employee\":{\"EXT_PDM\":\"" + publicTarget + "\"}}")
                .withProperty("gooci.ai-hub-url", "http://127.0.0.1:8888");
        LoginUserHolder.setUserId("employee");
        try {
            AccountLaunchTargets cloud = new AccountLaunchTargets(new ObjectMapper(), env, "1.1.1.1", "");
            assertEquals(publicTarget, cloud.resolve("EXT_PDM", null));
            assertEquals("http://127.0.0.1:9001/", cloud.resolve("EXT_PDM", "http://127.0.0.1:9001/"));
            assertEquals("http://127.0.0.1:8888", cloud.resolve("AI_HUB", publicTarget));
            assertEquals("http://127.0.0.1:8888", cloud.resolve("APP_EQKB", publicTarget));

            env.withProperty("GOOCI_DELIVERY_EDITION", "local");
            AccountLaunchTargets local = new AccountLaunchTargets(new ObjectMapper(), env, "1.1.1.1", "http://127.0.0.1:15214");
            assertEquals("http://127.0.0.1:8888", local.resolve("AI_HUB", publicTarget));
            assertEquals(publicTarget, local.resolve("EXT_PDM", publicTarget));
            assertEquals("http://127.0.0.1:9001/", local.resolve("EXT_PACK", "http://127.0.0.1:9001/"));
            assertEquals("http://127.0.0.1:15214/?entry=draw", local.resolve("EXT_YANWEI_ARCHIVE", publicTarget));
            assertEquals("http://127.0.0.1:15214/?entry=qc", local.resolve("EXT_YANWEI_QUALITY", publicTarget));

            MockEnvironment cloudEnv = new MockEnvironment().withProperty("GOOCI_ACCOUNT_LAUNCH_TARGETS", "{}");
            AccountLaunchTargets cloudYanwei = new AccountLaunchTargets(
                    new ObjectMapper(), cloudEnv, "1.1.1.1", "http://127.0.0.1:15214");
            assertEquals(
                    "http://127.0.0.1:15214/?entry=draw",
                    cloudYanwei.resolve("EXT_YANWEI_ARCHIVE", "http://127.0.0.1:15173/archive"));
        } finally {
            LoginUserHolder.clear();
        }
    }
}
