package com.fishing.backend.waterbody;

import com.fishing.backend.waterbody.dto.WaterBodySearchItem;
import com.fishing.backend.waterbody.dto.WaterBodySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Repository
public class WaterBodyCatalogRepository {

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    public WaterBodyCatalogRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate namedJdbc) {
        this.jdbc = jdbc;
        this.namedJdbc = namedJdbc;
    }

    public List<String> findFish(Long id) {
        return jdbc.queryForList("""
                SELECT f.name_ru
                FROM water_body_fish wf
                JOIN fish_species f ON f.id = wf.species_id
                WHERE wf.water_body_id = ?
                ORDER BY f.name_ru, f.id
                """, String.class, id);
    }

    public List<com.fishing.backend.waterbody.dto.WaterBodyFishItem> findFishDetails(Long id) {
        return jdbc.query("""
                SELECT f.id, f.name_ru, f.is_protected, wf.abundance
                FROM water_body_fish wf JOIN fish_species f ON f.id = wf.species_id
                WHERE wf.water_body_id = ? ORDER BY f.name_ru, f.id
                """, (rs, row) -> new com.fishing.backend.waterbody.dto.WaterBodyFishItem(
                rs.getLong("id"), rs.getString("name_ru"), rs.getBoolean("is_protected"),
                rs.getString("abundance") == null ? null : Abundance.valueOf(rs.getString("abundance"))), id);
    }

    public List<WaterBodySource> findSources(Long id) {
        return jdbc.query("""
                SELECT label, url
                FROM water_body_sources
                WHERE water_body_id = ?
                ORDER BY sort_order, id
                """, (rs, rowNum) -> new WaterBodySource(rs.getString("label"), rs.getString("url")), id);
    }

    public List<WaterBodySearchItem> searchPublished(String query, int limit) {
        // Подстроки всех слов должны присутствовать в объединённых полях.
        // strpos не трактует % и _ как шаблоны LIKE; параметры не вставляются в SQL.
        // Русские названия типов нужны для запросов «озеро», «водохранилище» и т.д.
        return namedJdbc.query("""
                WITH catalog AS (
                    SELECT w.id, w.name, w.water_type, w.district,
                           ST_Y(w.location) AS lat, ST_X(w.location) AS lon,
                           COALESCE(f.fish, ARRAY[]::text[]) AS fish,
                           replace(lower(concat_ws(' ', w.name, w.slug, w.district,
                               w.description, w.bottom, w.shoreline, w.access_notes,
                               w.water_type, CASE w.water_type
                                   WHEN 'LAKE' THEN 'озеро'
                                   WHEN 'RESERVOIR' THEN 'водохранилище'
                                   WHEN 'RIVER' THEN 'река'
                                   WHEN 'POND' THEN 'пруд'
                                   WHEN 'QUARRY' THEN 'карьер'
                                   ELSE 'другой водоём' END,
                               array_to_string(f.fish, ' '))), 'ё', 'е') AS searchable,
                           replace(lower(w.name), 'ё', 'е') AS normalized_name
                    FROM water_bodies w
                    LEFT JOIN LATERAL (
                        SELECT array_agg(s.name_ru::text ORDER BY s.name_ru, s.id) AS fish
                        FROM water_body_fish wf
                        JOIN fish_species s ON s.id = wf.species_id
                        WHERE wf.water_body_id = w.id
                    ) f ON true
                    WHERE w.is_published
                )
                SELECT id, name, water_type, district, lat, lon, fish
                FROM catalog
                WHERE NOT EXISTS (
                    SELECT 1 FROM unnest(string_to_array(:query, ' ')) AS terms(term)
                    WHERE strpos(searchable, term) = 0
                )
                ORDER BY CASE
                    WHEN normalized_name = :query THEN 0
                    WHEN strpos(normalized_name, :query) = 1 THEN 1
                    WHEN strpos(normalized_name, :query) > 0 THEN 2
                    ELSE 3 END, name, id
                LIMIT :limit
                """, Map.of("query", query, "limit", limit), (rs, rowNum) -> {
            Array array = rs.getArray("fish");
            List<String> fish;
            try {
                fish = List.copyOf(Arrays.asList((String[]) array.getArray()));
            } finally {
                array.free();
            }
            return new WaterBodySearchItem(rs.getLong("id"), rs.getString("name"),
                    WaterType.valueOf(rs.getString("water_type")), rs.getDouble("lat"),
                    rs.getDouble("lon"), rs.getString("district"), fish);
        });
    }
}
