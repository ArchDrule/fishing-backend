package com.fishing.backend.waterbody;

import com.fishing.backend.common.FieldValidationException;
import com.fishing.backend.fish.FishSpeciesRepository;
import com.fishing.backend.waterbody.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.net.URI;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AdminWaterBodyService {
    private final JdbcTemplate jdbc;
    private final WaterBodyCatalogRepository catalog;
    private final FishSpeciesRepository fish;

    @Transactional
    public AdminWaterBodyResponse create(AdminWaterBodyRequest r) {
        validate(r);
        Long id;
        try {
            id = jdbc.queryForObject("""
                INSERT INTO water_bodies (name, slug, water_type, location, description, district,
                    access_type, access_notes, has_parking, parking_notes, rules_notes, data_source, is_published, verified_at)
                VALUES (?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?),4326), ?, ?, ?, ?, ?, ?, ?, ?, ?, clock_timestamp())
                RETURNING id
                """, Long.class, r.name().strip(), r.slug(), r.waterType().name(), r.lon(), r.lat(),
                r.description(), r.district(), r.accessType().name(), r.accessNotes(), r.hasParking(),
                r.parkingNotes(), r.rulesNotes(), r.dataSource().strip(), r.isPublished());
        } catch (DuplicateKeyException ex) { throw conflict(); }
        applyDetails(id, r);
        return find(id).orElseThrow();
    }

    @Transactional
    public Optional<AdminWaterBodyResponse> update(Long id, AdminWaterBodyRequest r) {
        validate(r);
        try {
            if (jdbc.update("""
                UPDATE water_bodies SET name=?, slug=?, water_type=?, location=ST_SetSRID(ST_MakePoint(?, ?),4326),
                    description=?, district=?, access_type=?, access_notes=?, has_parking=?, parking_notes=?,
                    rules_notes=?, data_source=?, is_published=?, verified_at=clock_timestamp()
                WHERE id=?
                """, r.name().strip(), r.slug(), r.waterType().name(), r.lon(), r.lat(),
                r.description(), r.district(), r.accessType().name(), r.accessNotes(), r.hasParking(),
                r.parkingNotes(), r.rulesNotes(), r.dataSource().strip(), r.isPublished(), id) == 0) return Optional.empty();
        } catch (DuplicateKeyException ex) { throw conflict(); }
        applyDetails(id, r);
        return find(id);
    }

    @Transactional(readOnly=true)
    public Optional<AdminWaterBodyResponse> find(Long id) {
        // Fetch basic row first, then related collections on the same connection/transaction.
        return jdbc.query("""
                SELECT *, ST_Y(location) AS lat, ST_X(location) AS lon FROM water_bodies WHERE id=?
                """, (rs, row) -> new AdminWaterBodyResponse(rs.getLong("id"), rs.getString("name"), rs.getString("slug"),
                WaterType.valueOf(rs.getString("water_type")), rs.getDouble("lat"), rs.getDouble("lon"),
                rs.getString("description"), rs.getString("district"), AccessType.valueOf(rs.getString("access_type")),
                rs.getString("access_notes"), rs.getObject("has_parking", Boolean.class), rs.getString("parking_notes"),
                rs.getString("rules_notes"), rs.getString("data_source"), rs.getBoolean("is_published"),
                rs.getTimestamp("verified_at") == null ? null : rs.getTimestamp("verified_at").toInstant(),
                new AdminWaterBodyRequest.Characteristics(rs.getObject("area_km2", Double.class),
                    rs.getObject("mean_depth_m", Double.class), rs.getObject("max_depth_m", Double.class),
                    rs.getObject("altitude_m", Double.class), rs.getString("bottom"), rs.getString("shoreline"), rs.getString("data_note")),
                List.of(), List.of()), id).stream().findFirst().map(x -> new AdminWaterBodyResponse(
                    x.id(), x.name(), x.slug(), x.waterType(), x.lat(), x.lon(), x.description(), x.district(), x.accessType(),
                    x.accessNotes(), x.hasParking(), x.parkingNotes(), x.rulesNotes(), x.dataSource(), x.isPublished(),
                    x.verifiedAt(), x.characteristics(), catalog.findFishDetails(id), catalog.findSources(id)));
    }

    private void validate(AdminWaterBodyRequest r) {
        if (!Double.isFinite(r.lat()) || !Double.isFinite(r.lon()))
            throw new FieldValidationException("location", "Некорректные координаты.");
        var c = r.characteristics();
        if (c != null) {
            for (Double value : new Double[]{c.areaKm2(), c.meanDepthM(), c.maxDepthM(), c.altitudeM()})
                if (value != null && !Double.isFinite(value)) throw new FieldValidationException("characteristics", "Некорректное число.");
            if (c.meanDepthM()!=null && c.maxDepthM()!=null && c.meanDepthM()>c.maxDepthM())
                throw new FieldValidationException("characteristics.meanDepthM", "Средняя глубина не может превышать максимальную.");
        }
        if (r.fishDetails()!=null) {
            var ids = new HashSet<Long>();
            for (var link : r.fishDetails()) {
                if (!ids.add(link.speciesId()) || !fish.exists(link.speciesId()))
                    throw new FieldValidationException("fishDetails", "Повторяющийся или неизвестный вид рыбы.");
            }
        }
        if (r.sources()!=null) {
            var urls = new HashSet<String>();
            for (var source : r.sources()) {
                try {
                    URI url = URI.create(source.url());
                    if (url.getHost()==null || url.getUserInfo()!=null || !urls.add(source.url())) throw new IllegalArgumentException();
                } catch (IllegalArgumentException ex) {
                    throw new FieldValidationException("sources", "Некорректная или повторяющаяся ссылка.");
                }
            }
        }
    }

    private void applyDetails(Long id, AdminWaterBodyRequest r) {
        var c = r.characteristics();
        if (c!=null) jdbc.update("""
            UPDATE water_bodies SET area_km2=?, mean_depth_m=?, max_depth_m=?, altitude_m=?,
                bottom=?, shoreline=?, data_note=? WHERE id=?
            """, c.areaKm2(), c.meanDepthM(), c.maxDepthM(), c.altitudeM(), c.bottom(), c.shoreline(), c.dataNote(), id);
        if (r.fishDetails()!=null) {
            jdbc.update("DELETE FROM water_body_fish WHERE water_body_id=?", id);
            for (var link : r.fishDetails()) jdbc.update("INSERT INTO water_body_fish (water_body_id,species_id,abundance) VALUES (?,?,?)",
                    id, link.speciesId(), link.abundance()==null ? null : link.abundance().name());
        }
        if (r.sources()!=null) {
            jdbc.update("DELETE FROM water_body_sources WHERE water_body_id=?", id);
            int order=0;
            for (var source : r.sources()) jdbc.update("INSERT INTO water_body_sources (water_body_id,label,url,sort_order) VALUES (?,?,?,?)",
                    id, source.label().strip(), source.url(), order++);
        }
    }

    private ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "slug уже занят.");
    }
}
