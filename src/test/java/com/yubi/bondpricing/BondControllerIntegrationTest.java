package com.yubi.bondpricing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BondControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void fullBondLifecycleWorksEndToEnd() throws Exception {
        String createJson = """
                {
                  "issueDate": "2025-01-15",
                  "maturityDate": "2030-01-15",
                  "faceValue": 1000,
                  "couponRate": 0.06,
                  "frequency": "SEMI_ANNUAL",
                  "dayCount": "THIRTY_360"
                }
                """;

        MvcResult created = mockMvc.perform(post("/api/v1/bonds")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andReturn();

        String body = created.getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        // Price at 6% yield -> par (1000)
        mockMvc.perform(post("/api/v1/bonds/" + id + "/price")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"yield\": 0.06}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cleanPrice").value(1000.0));

        // Risk metrics
        mockMvc.perform(get("/api/v1/bonds/" + id + "/risk?yield=0.06"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.macaulayDuration").isNumber())
                .andExpect(jsonPath("$.convexity").isNumber());

        // Elasticity
        mockMvc.perform(post("/api/v1/bonds/" + id + "/elasticity")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderSize\": 100000, \"availableLiquidity\": 1000000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adjustedPrice").value(1002.0));
    }

    @Test
    void unknownBondReturns404() throws Exception {
        mockMvc.perform(get("/api/v1/bonds/nonexistent/cashflows"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }
}