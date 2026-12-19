package com.fms.hr_crm.app.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The single-container image: the app serves the built web app next to the API, on one origin. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WebAppServingIntegrationTest {

    private static final Path WEB_DIR = createWebDir();

    @Autowired private MockMvc mvc;

    @DynamicPropertySource
    static void webDir(DynamicPropertyRegistry registry) {
        registry.add("app.web.dir", WEB_DIR::toString);
    }

    @Test
    void rootAndPageUrlsServeIndexHtmlWithTheWebAppPolicy() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/index.html")).andExpect(status().isOk())
                .andExpect(content().string(containsString("hr-crm-app")))
                .andExpect(header().string("Content-Security-Policy", containsString("connect-src 'self'")))
                .andExpect(header().string("Cache-Control", containsString("no-cache")));
        mvc.perform(get("/tenant/leads/42")).andExpect(status().isOk())
                .andExpect(content().string(containsString("hr-crm-app")));
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("hr-crm-app")));
    }

    @Test
    void hashedAssetsAreCachedForAYear() throws Exception {
        mvc.perform(get("/assets/index-abc123.js")).andExpect(status().isOk())
                .andExpect(content().string(containsString("console")))
                .andExpect(header().string("Cache-Control", containsString("max-age=31536000")));
    }

    @Test
    void backendPathsAreNotTurnedIntoPages() throws Exception {
        // still protected by the module chain, not answered with index.html
        mvc.perform(get("/api/tenant/leads")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/unknown-thing")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(content().string(containsString("UP")));
        mvc.perform(post("/auth/login").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void writesToPagePathsAreNotAllowed() throws Exception {
        mvc.perform(post("/tenant/leads")).andExpect(status().isUnauthorized());
    }

    private static Path createWebDir() {
        try {
            Path dir = Files.createTempDirectory("hr-crm-web");
            Files.writeString(dir.resolve("index.html"), "<!doctype html><div id=\"hr-crm-app\"></div>");
            Files.createDirectories(dir.resolve("assets"));
            Files.writeString(dir.resolve("assets/index-abc123.js"), "console.log('app')");
            dir.toFile().deleteOnExit();
            return dir;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
