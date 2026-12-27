package com.fishing.backend.catches;

import com.fishing.backend.TestcontainersConfiguration;
import com.fishing.backend.user.UserEntity;
import com.fishing.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.UUID;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CatchControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    UUID owner;
    UUID other;
    Long species;
    Long lake;
    Long otherLake;
    byte[] image;

    @BeforeEach
    void prepare() throws Exception {
        owner = user();
        other = user();
        species = jdbc.queryForObject("SELECT id FROM fish_species WHERE slug = 'karas'", Long.class);
        lake = jdbc.queryForObject("SELECT id FROM water_bodies WHERE slug = 'turgoyak'", Long.class);
        otherLake = jdbc.queryForObject("SELECT id FROM water_bodies WHERE slug = 'sugoyak'", Long.class);
        image = png(0x003366);
    }

    private UUID user() {
        // A real FK target is required even with a mock Jwt.
        return users.saveAndFlush(new UserEntity(UUID.randomUUID() + "@test.example",
                "test-hash", "Test User")).getId();
    }

    private byte[] png(int color) throws Exception {
        BufferedImage buffered = new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB);
        buffered.setRGB(1, 1, color);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(buffered, "png", output);
        return output.toByteArray();
    }

    private void assertSamePixels(byte[] original, byte[] sanitized) throws Exception {
        var before = ImageIO.read(new java.io.ByteArrayInputStream(original));
        var after = ImageIO.read(new java.io.ByteArrayInputStream(sanitized));
        assertThat(after.getWidth()).isEqualTo(before.getWidth());
        assertThat(after.getHeight()).isEqualTo(before.getHeight());
        for (int x=0; x<before.getWidth(); x++)
            for (int y=0; y<before.getHeight(); y++)
                assertThat(after.getRGB(x,y)).isEqualTo(before.getRGB(x,y));
    }

    private MockMultipartFile data(String json) {
        return new MockMultipartFile("data", "data.json", MediaType.APPLICATION_JSON_VALUE,
                json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private MockMultipartFile photo(byte[] bytes) {
        return new MockMultipartFile("photo", "catch.png", MediaType.IMAGE_PNG_VALUE, bytes);
    }

    private String payload(Long bodyId) {
        return objectMapper.writeValueAsString(Map.of(
                "waterBodyId", bodyId, "speciesId", species, "caughtAt", "2026-12-27T09:30:00Z",
                "weightG", 450, "lengthCm", 25.5, "bait", "мотыль", "rig", "проводка",
                "notes", "заметка", "visibility", "PRIVATE", "weather", "{\"temperature\":-12}"));
    }

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor as(UUID id) {
        return SecurityMockMvcRequestPostProcessors.jwt().jwt(jwt -> jwt.subject(id.toString()));
    }

    private MvcResult create(UUID userId, Long bodyId) throws Exception {
        return mockMvc.perform(multipart("/api/v1/catches")
                        .file(data(payload(bodyId))).file(photo(image)).with(as(userId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.speciesId").value(species.intValue()))
                .andExpect(jsonPath("$.speciesName").value("карась"))
                .andExpect(jsonPath("$.speciesSource").value("USER"))
                .andExpect(jsonPath("$.weightG").value(450))
                .andExpect(jsonPath("$.photo.contentType").value("image/png"))
                .andExpect(jsonPath("$.photo.width").value(4))
                .andExpect(jsonPath("$.photo.height").value(3))
                .andReturn();
    }

    private String field(MvcResult result, String name) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).get(name).asText();
    }

    @Test
    void searchKeepsArrayContractAndFiltersActiveOwnerRecords() throws Exception {
        create(owner, lake);
        create(owner, otherLake);
        create(other, lake);
        String deleted = field(create(owner, lake), "id");
        mockMvc.perform(delete("/api/v1/catches/{id}", deleted).with(as(owner))).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/catches/search").param("waterBodyId", lake.toString())
                .param("speciesId", species.toString()).param("bait", "МОТЫЛЬ").param("season", "winter")
                .param("aroundDate", "2027-12-27").param("windowDays", "0").param("size", "1").with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(owner.toString()));
        mockMvc.perform(get("/api/v1/catches/search").param("size", "101").with(as(owner)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/catches/search").param("aroundDate", "2027-12-27").with(as(owner)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/catches/search")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/catches").with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM events WHERE event_type='CATCH_CREATED' AND user_id=?",
                Long.class, owner)).isEqualTo(3L);
    }

    @Test
    void catalogAndFilteredHistoryAndAuthenticatedPhoto() throws Exception {
        mockMvc.perform(get("/api/v1/fish-species"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.hasItem(species.intValue())));
        MvcResult created = create(owner, lake);
        String id = field(created, "id");
        assertThat(Instant.parse(field(created, "caughtAt"))).isEqualTo(Instant.parse("2026-12-27T09:30:00Z"));
        assertThat(Instant.parse(field(created, "createdAt"))).isNotNull();
        create(owner, otherLake);
        create(other, lake);

        mockMvc.perform(get("/api/v1/catches").with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/v1/catches").param("waterBodyId", lake.toString()).with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(get("/api/v1/catches/{id}/photo", id).with(as(owner)))
                .andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(result -> assertSamePixels(image, result.getResponse().getContentAsByteArray()));
        mockMvc.perform(get("/api/v1/catches/{id}/photo", id)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/catches/{id}/photo", id).with(as(other))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/catches/{id}", id).with(as(other))).andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/catches/{id}", id).with(as(other))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/catches/{id}", id).with(as(other))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/catches/{id}", id).with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photo.id").exists());
    }

    @Test
    void requiredFieldsAndValidation() throws Exception {
        mockMvc.perform(multipart("/api/v1/catches").file(data(payload(lake))).with(as(owner)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.photo").exists());
        mockMvc.perform(multipart("/api/v1/catches")
                        .file(data(payload(lake).replace("\"speciesId\":" + species, "\"speciesId\":null")))
                        .file(photo(image)).with(as(owner)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.speciesId").exists());
        mockMvc.perform(multipart("/api/v1/catches")
                        .file(data(payload(lake).replace("\"speciesId\":" + species, "\"speciesId\":999999999")))
                        .file(photo(image)).with(as(owner)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.speciesId").exists());
        mockMvc.perform(multipart("/api/v1/catches")
                        .file(data(payload(lake).replace("\"weightG\":450", "\"weightG\":-1")
                                .replace("\"lengthCm\":25.5", "\"lengthCm\":25.55")))
                        .file(photo(image)).with(as(owner)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.weightG").exists())
                .andExpect(jsonPath("$.fieldErrors.lengthCm").exists());
        mockMvc.perform(multipart("/api/v1/catches")
                        .file(data(payload(lake).replace("\"weightG\":450", "\"weightG\":1.5")))
                        .file(photo(image)).with(as(owner)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/v1/catches")
                        .file(data(payload(lake))).file(photo(new byte[]{1, 2, 3})).with(as(owner)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.photo").exists());
        mockMvc.perform(multipart("/api/v1/catches")
                        .file(data(payload(lake))).file(photo(image)).file(photo(image)).with(as(owner)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.photo").exists());
        mockMvc.perform(post("/api/v1/catches").contentType(MediaType.APPLICATION_JSON)
                        .content(payload(lake)).with(as(owner)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.photo").exists());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catches WHERE user_id = ?", Long.class, owner)).isZero();
    }

    @Test
    void patchClearsNullableFieldsAndAtomicallyReplacesPhoto() throws Exception {
        MvcResult created = create(owner, lake);
        String id = field(created, "id");
        String photoId = objectMapper.readTree(created.getResponse().getContentAsString()).get("photo").get("id").asText();

        mockMvc.perform(patch("/api/v1/catches/{id}", id).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"weightG\":null,\"lengthCm\":null,\"notes\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.weightG").doesNotExist())
                .andExpect(jsonPath("$.lengthCm").doesNotExist()).andExpect(jsonPath("$.notes").doesNotExist())
                .andExpect(jsonPath("$.bait").value("мотыль")).andExpect(jsonPath("$.photo.id").value(photoId));
        mockMvc.perform(patch("/api/v1/catches/{id}", id).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"speciesId\":null}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.speciesId").exists());

        mockMvc.perform(multipart(HttpMethod.PATCH, "/api/v1/catches/{id}", id)
                        .file(data("{\"bait\":\"new\"}")).file(photo(new byte[]{1, 2})).with(as(owner)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/catches/{id}", id).with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bait").value("мотыль"))
                .andExpect(jsonPath("$.photo.id").value(photoId));

        byte[] replacement = png(0x00ff00);
        MvcResult updated = mockMvc.perform(multipart(HttpMethod.PATCH, "/api/v1/catches/{id}", id)
                        .file(data("{}")).file(photo(replacement)).with(as(owner)))
                .andExpect(status().isOk()).andReturn();
        assertThat(objectMapper.readTree(updated.getResponse().getContentAsString()).get("photo").get("id").asText())
                .isNotEqualTo(photoId);
        assertThat(Instant.parse(field(updated, "updatedAt"))).isAfterOrEqualTo(Instant.parse(field(created, "createdAt")));
        mockMvc.perform(get("/api/v1/catches/{id}/photo", id).with(as(owner)))
                .andExpect(status().isOk()).andExpect(result -> assertSamePixels(replacement, result.getResponse().getContentAsByteArray()));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catch_photos WHERE catch_id = ?",
                Long.class, UUID.fromString(id))).isEqualTo(1L);
    }

    @Test
    void legacyCatchCanBeReadAndRepairedWithoutDeletingOldData() throws Exception {
        UUID legacy = jdbc.queryForObject("""
                INSERT INTO catches (user_id, water_body_id, caught_at)
                VALUES (?, ?, now()) RETURNING id
                """, UUID.class, owner, lake);
        mockMvc.perform(get("/api/v1/catches/{id}", legacy).with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photo").doesNotExist());
        mockMvc.perform(patch("/api/v1/catches/{id}", legacy).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"speciesId\":" + species + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.photo").exists());
        mockMvc.perform(multipart(HttpMethod.PATCH, "/api/v1/catches/{id}", legacy)
                        .file(data("{\"speciesId\":" + species + "}")).file(photo(image)).with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photo.id").exists())
                .andExpect(jsonPath("$.speciesId").value(species.intValue()));
    }

    @Test
    void deletedCatchCannotBeFetchedUpdatedOrDownloaded() throws Exception {
        String id = field(create(owner, lake), "id");
        mockMvc.perform(delete("/api/v1/catches/{id}", id).with(as(owner))).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/catches").param("waterBodyId", lake.toString()).with(as(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/catches/{id}", id).with(as(owner))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/catches/{id}/photo", id).with(as(owner))).andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v1/catches/{id}", id).with(as(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"late edit\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/catches/{id}", id).with(as(owner))).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM catches WHERE id = ?",
                Boolean.class, UUID.fromString(id))).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM catch_photos WHERE catch_id = ?",
                Long.class, UUID.fromString(id))).isZero();
    }
}
