package com.fishing.backend.analytics;

import com.fishing.backend.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AnalyticsMergeTest {
    @Autowired MockMvc mvc;

    @Test
    void guestCanRecordMapButOnlyAdminCanReadMetricsAndCreationCannotBeForged() throws Exception {
        mvc.perform(post("/api/v1/events").contentType("application/json")
                .content("{\"eventType\":\"MAP_OPENED\",\"sessionId\":\"merge-test\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/events").contentType("application/json")
                .content("{\"eventType\":\"CATCH_CREATED\"}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/metrics/summary")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/metrics/summary").with(SecurityMockMvcRequestPostProcessors.jwt()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/metrics/summary").with(SecurityMockMvcRequestPostProcessors.jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.map_opened").isNumber())
                .andExpect(jsonPath("$.catch_created").isNumber());
    }
}
