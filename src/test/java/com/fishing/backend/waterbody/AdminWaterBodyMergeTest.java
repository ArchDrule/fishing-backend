package com.fishing.backend.waterbody;

import com.fishing.backend.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;
import java.util.UUID;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminWaterBodyMergeTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor admin() {
        return SecurityMockMvcRequestPostProcessors.jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("role","ADMIN"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }

    private String payload(boolean published) {
        return """
            {"name":"Тестовый водоём","slug":"merge-test","waterType":"LAKE","lat":55.1,"lon":61.1,
             "accessType":"UNKNOWN","dataSource":"Тест","isPublished":%s}
            """.formatted(published);
    }

    @Test
    void roleGuardAndAdminRoundTripPreserveExtendedCatalog() throws Exception {
        Long fish=jdbc.queryForObject("SELECT id FROM fish_species WHERE slug='karas'", Long.class);
        String extended=payload(false).strip().replaceFirst("}$", """
            ,"characteristics":{"areaKm2":3.0,"meanDepthM":2.0,"maxDepthM":4.0},
            "fishDetails":[{"speciesId":%d,"abundance":"COMMON"}],
            "sources":[{"label":"Название источника","url":"https://example.test/lake"}]}
            """.formatted(fish));
        mvc.perform(post("/api/v1/admin/water-bodies").contentType("application/json").content(extended))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/admin/water-bodies").with(SecurityMockMvcRequestPostProcessors.jwt())
                .contentType("application/json").content(extended)).andExpect(status().isForbidden());
        var created=mvc.perform(post("/api/v1/admin/water-bodies").with(admin())
                .contentType("application/json").content(extended)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fishDetails[0].abundance").value("COMMON")).andReturn();
        long id=mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/v1/water-bodies/{id}",id)).andExpect(status().isNotFound());
        mvc.perform(put("/api/v1/admin/water-bodies/{id}",id).with(admin()).contentType("application/json").content(payload(true)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.characteristics.areaKm2").value(3.0))
                .andExpect(jsonPath("$.sources[0].label").value("Название источника"));
        mvc.perform(get("/api/v1/water-bodies/{id}",id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fish[0]").value("карась"))
                .andExpect(jsonPath("$.fishDetails[0].abundance").value("COMMON"))
                .andExpect(jsonPath("$.areaKm2").value(3.0));
    }
}
