package com.gettogether.recap.internal;

import com.gettogether.TestJwtTokens;
import com.gettogether.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@TestPropertySource(locations = "classpath:wrapped-test.properties")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class WrappedDisabledTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TestJwtTokens tokens;

    @Test
    void respondsServiceUnavailableWhenNoModelIsConfigured() throws Exception {
        mockMvc.perform(post("/me/wrapped").header(HttpHeaders.AUTHORIZATION, tokens.bearer(1L)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("AI Wrapped is not enabled on this server"));
        mockMvc.perform(get("/me/wrapped").header(HttpHeaders.AUTHORIZATION, tokens.bearer(1L)))
                .andExpect(status().isServiceUnavailable());
    }
}
