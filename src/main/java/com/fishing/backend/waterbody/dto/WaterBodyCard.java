
package com.fishing.backend.waterbody.dto;

import com.fishing.backend.waterbody.AccessType;
import com.fishing.backend.waterbody.WaterType;

import java.time.Instant;
import java.util.List;

// Публичная карточка. Внутренний data_source по-прежнему не раскрывается.
public record WaterBodyCard(
        Long id,
        String name,
        WaterType waterType,
        double lat,
        double lon,
        String description,
        String district,
        AccessType accessType,
        String accessNotes,
        Boolean hasParking,
        String parkingNotes,
        String rulesNotes,
        Instant verifiedAt,
        Double areaKm2,
        Double meanDepthM,
        Double maxDepthM,
        Double altitudeM,
        String bottom,
        String shoreline,
        String dataNote,
        List<String> fish,
        List<WaterBodySource> sources,
        List<WaterBodyFishItem> fishDetails) {
}
