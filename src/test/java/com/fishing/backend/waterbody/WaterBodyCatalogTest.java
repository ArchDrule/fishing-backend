package com.fishing.backend.waterbody;

import com.fishing.backend.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class WaterBodyCatalogTest {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;

    @Test
    void seedAndCardContainActualCatalogData() throws Exception {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM water_bodies WHERE is_published", Long.class)).isEqualTo(10L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fish_species", Long.class)).isEqualTo(19L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM water_body_fish", Long.class)).isEqualTo(77L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM water_body_sources", Long.class)).isEqualTo(24L);
        Long id = jdbc.queryForObject("SELECT id FROM water_bodies WHERE slug = 'turgoyak'", Long.class);
        mockMvc.perform(get("/api/v1/water-bodies/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Озеро Тургояк"))
                .andExpect(jsonPath("$.areaKm2").value(26.4))
                .andExpect(jsonPath("$.meanDepthM").value(19.1))
                .andExpect(jsonPath("$.maxDepthM").value(32.5))
                .andExpect(jsonPath("$.altitudeM").value(319))
                .andExpect(jsonPath("$.accessType").value("UNKNOWN"))
                .andExpect(jsonPath("$.fish", hasItem("сиг")))
                .andExpect(jsonPath("$.fishDetails[*].nameRu", hasItem("сиг")))
                .andExpect(jsonPath("$.fishDetails[0].speciesId").exists())
                .andExpect(jsonPath("$.sources.length()").value(3))
                .andExpect(jsonPath("$.sources[0].url").value("https://base.garant.ru/8701481/"))
                .andExpect(jsonPath("$.sources[1].label").value("Тургояк (озеро) — обзор"))
                .andExpect(jsonPath("$.dataSource").doesNotExist());
    }

    @Test
    void unknownDepthsAreNotFilledWithDemoValues() throws Exception {
        Long id = jdbc.queryForObject("SELECT id FROM water_bodies WHERE slug = 'itkul'", Long.class);
        mockMvc.perform(get("/api/v1/water-bodies/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meanDepthM").doesNotExist())
                .andExpect(jsonPath("$.maxDepthM").doesNotExist());
    }

    @Test
    void searchIsGlobalAndSupportsMultipleFieldsAndYo() throws Exception {
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "  КУНАШАК щука  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("Озеро Уелги")))
                .andExpect(jsonPath("$[*].name", hasItem("Озеро Калды")));
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "ерш Тургояк"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Озеро Тургояк"))
                .andExpect(jsonPath("$[0].fish", hasItem("ёрш")))
                .andExpect(jsonPath("$[0].lat").value(55.15))
                .andExpect(jsonPath("$[0].lon").value(60.0667));
    }

    @Test
    void searchHidesDraftsAndRespectsLimit() throws Exception {
        jdbc.update("UPDATE water_bodies SET is_published = false WHERE slug = 'turgoyak'");
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "Тургояк"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "озеро").param("limit", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        // В V3 озеро Калды содержит "30%" в описании береговой линии.
        // strpos ищет % буквально, а не как шаблон LIKE: возвращается только Калды.
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Озеро Калды"));
    }

    @Test
    void searchValidatesParameters() throws Exception {
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "   "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/water-bodies/search"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "щука").param("limit", "101"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/water-bodies/search").param("q", "а".repeat(201)))
                .andExpect(status().isBadRequest());
    }
}
