package com.quiz.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "quiz.cors-allowed-origins=http://localhost:5173,http://127.0.0.1:5173")
class CorsConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void normalizesCommaSeparatedAndWhitespaceOrigins() {
        QuizProperties props = new QuizProperties();
        props.setCorsAllowedOrigins(List.of("http://localhost:5173, http://127.0.0.1:5173\r"));
        assertEquals(List.of("http://localhost:5173", "http://127.0.0.1:5173"), props.getCorsAllowedOrigins());
    }

    @Test
    void allowsCorsPreflightFromLocalhost5173() throws Exception {
        mockMvc.perform(options("/api/games/join")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
