package com.fishing.backend.catches;

import com.fishing.backend.catches.dto.CatchPhotoResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

@Repository
@RequiredArgsConstructor
public class CatchPhotoRepository {
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;

    private static CatchPhotoResponse metadata(ResultSet rs) throws SQLException {
        return new CatchPhotoResponse(rs.getObject("id", UUID.class), rs.getString("content_type"),
                rs.getLong("size_bytes"), rs.getObject("width", Integer.class),
                rs.getObject("height", Integer.class), rs.getTimestamp("created_at").toInstant());
    }

    public Map<UUID, CatchPhotoResponse> findMetadata(Collection<UUID> catchIds) {
        if (catchIds.isEmpty()) return Map.of();
        Map<UUID, CatchPhotoResponse> result = new HashMap<>();
        namedJdbc.query("""
                SELECT catch_id, id, content_type, size_bytes, width, height, created_at
                FROM catch_photos WHERE catch_id IN (:ids) AND content IS NOT NULL
                """, Map.of("ids", catchIds), (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                result.put(rs.getObject("catch_id", UUID.class), metadata(rs)));
        return result;
    }

    public Optional<StoredPhoto> findContent(UUID catchId) {
        return jdbc.query("""
                SELECT content_type, content FROM catch_photos
                WHERE catch_id = ? AND content IS NOT NULL
                """, (rs, row) -> new StoredPhoto(rs.getString("content_type"), rs.getBytes("content")), catchId)
                .stream().findFirst();
    }

    public void replace(UUID catchId, PhotoValidator.ValidatedPhoto photo) {
        delete(catchId);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO catch_photos (id, catch_id, storage_key, content_type,
                    size_bytes, width, height, content)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, catchId, "db:" + id, photo.contentType(), (long) photo.bytes().length,
                photo.width(), photo.height(), photo.bytes());
    }

    public void delete(UUID catchId) {
        jdbc.update("DELETE FROM catch_photos WHERE catch_id = ?", catchId);
    }

    public record StoredPhoto(String contentType, byte[] bytes) {}
}
