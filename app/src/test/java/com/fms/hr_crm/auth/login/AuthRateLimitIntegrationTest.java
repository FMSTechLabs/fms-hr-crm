package com.fms.hr_crm.auth.login;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Step 2.4 (D7): the public auth endpoints answer 429 once one address goes over its limit. */
@SpringBootTest(properties = {"app.rate-limit.enabled=true", "app.rate-limit.email-links.requests=2",
        "app.rate-limit.email-links.period=1h"})
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AuthRateLimitIntegrationTest {

    @Autowired MockMvc mockMvc;

    @Test
    void forgotPasswordIsLimitedPerAddress() throws Exception {
        for (int i = 0; i < 2; i++) {
            forgot("203.0.113.7").andExpect(status().isAccepted());
        }
        forgot("203.0.113.7").andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        forgot("203.0.113.8").andExpect(status().isAccepted());
    }

    private org.springframework.test.web.servlet.ResultActions forgot(String ip) throws Exception {
        return mockMvc.perform(post("/auth/password/forgot").with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nobody@limit.local\"}"));
    }
}
