package com.fishing.backend.fish;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
@RequiredArgsConstructor
public class FishSpeciesRepository {
    private final JdbcTemplate jdbc;

    public List<FishSpeciesItem> findAll() {
        return jdbc.query("SELECT id, name_ru, name_lat, min_catch_size_cm, is_protected, release_advice FROM fish_species ORDER BY name_ru, id",
                (rs, row) -> new FishSpeciesItem(rs.getLong("id"), rs.getString("name_ru"),
                        rs.getString("name_lat"), rs.getBigDecimal("min_catch_size_cm"),
                        rs.getBoolean("is_protected"), rs.getString("release_advice")));
    }

    public boolean exists(Long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM fish_species WHERE id = ?)", Boolean.class, id));
    }
}
