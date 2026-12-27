package com.fishing.backend.waterbody.dto;
import com.fishing.backend.waterbody.*;
import java.time.Instant;
import java.util.List;

public record AdminWaterBodyResponse(Long id, String name, String slug, WaterType waterType,
        double lat, double lon, String description, String district, AccessType accessType,
        String accessNotes, Boolean hasParking, String parkingNotes, String rulesNotes,
        String dataSource, boolean isPublished, Instant verifiedAt,
        AdminWaterBodyRequest.Characteristics characteristics,
        List<WaterBodyFishItem> fishDetails, List<WaterBodySource> sources) {}
