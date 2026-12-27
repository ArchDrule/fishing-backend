package com.fishing.backend.analytics;

import com.fishing.backend.analytics.dto.EventRequest;
import com.fishing.backend.common.FieldValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AnalyticsService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    @Transactional
    public void record(EventRequest request, UUID userId) {
        if (request.eventType()==EventType.CATCH_CREATED)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CATCH_CREATED регистрируется сервером после создания улова.");
        if (request.eventType()==EventType.CATCH_HISTORY_VIEWED && userId==null)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Требуется вход.");
        if (request.waterBodyId()!=null && !Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM water_bodies WHERE id=? AND is_published)", Boolean.class, request.waterBodyId())))
            throw new FieldValidationException("waterBodyId", "Водоём не найден.");
        String props=request.properties()==null ? "{}" : request.properties();
        try {
            var json=objectMapper.readTree(props);
            if (json==null || !json.isObject()) throw new IllegalArgumentException();
        } catch (Exception ex) { throw new FieldValidationException("properties", "Ожидается JSON-объект в строке."); }
        insert(request.eventType(), userId, request.sessionId(), request.waterBodyId(), props);
    }

    // Called in the same transaction as a new catch, never on idempotent retry or edit.
    public void recordCreation(UUID userId, Long waterBodyId) {
        insert(EventType.CATCH_CREATED, userId, null, waterBodyId, "{}");
    }

    private void insert(EventType type, UUID userId, String sessionId, Long waterBodyId, String properties) {
        jdbc.update("""
            INSERT INTO events (event_type,user_id,session_id,water_body_id,properties)
            VALUES (?,?,?,?,CAST(? AS jsonb))
            """, type.name(), userId, sessionId, waterBodyId, properties);
    }

    @Transactional(readOnly=true)
    public Map<String,Object> getSummary() {
        var result=new LinkedHashMap<String,Object>();
        for (EventType type : EventType.values())
            result.put(type.name().toLowerCase(Locale.ROOT), 0L);
        result.put("unique_users_map_opened", 0L);
        result.put("unique_users_catch_created", 0L);
        jdbc.query("""
            SELECT event_type, count(*) AS total, count(DISTINCT user_id) AS unique_users
            FROM events WHERE created_at >= now() - interval '30 days' GROUP BY event_type
            """, (org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                String type=rs.getString("event_type").toLowerCase(Locale.ROOT);
                if (result.containsKey(type)) result.put(type, rs.getLong("total"));
                if (type.equals("map_opened") || type.equals("catch_created"))
                    result.put("unique_users_"+type, rs.getLong("unique_users"));
            });
        return result;
    }
}
