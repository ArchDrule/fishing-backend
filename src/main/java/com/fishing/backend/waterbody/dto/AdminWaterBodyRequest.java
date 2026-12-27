package com.fishing.backend.waterbody.dto;

import com.fishing.backend.waterbody.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record AdminWaterBodyRequest(
        @NotBlank @Size(max=200) String name,
        @NotBlank @Size(max=200) @Pattern(regexp="[a-z0-9]+(-[a-z0-9]+)*") String slug,
        @NotNull WaterType waterType,
        @NotNull @DecimalMin("-90") @DecimalMax("90") Double lat,
        @NotNull @DecimalMin("-180") @DecimalMax("180") Double lon,
        String description, @Size(max=150) String district, @NotNull AccessType accessType,
        String accessNotes, Boolean hasParking, String parkingNotes, String rulesNotes,
        @NotBlank String dataSource, boolean isPublished,
        @Valid Characteristics characteristics,
        @Size(max=200) List<@NotNull @Valid FishLink> fishDetails,
        @Size(max=100) List<@NotNull @Valid Source> sources) {
    // When the object is absent, existing characteristics are preserved.
    // When supplied, null values clear the corresponding fields.
    public record Characteristics(@Positive Double areaKm2, @Positive Double meanDepthM,
            @Positive Double maxDepthM, Double altitudeM, String bottom, String shoreline, String dataNote) {}
    public record FishLink(@NotNull @Positive Long speciesId, Abundance abundance) {}
    public record Source(@NotBlank @Size(max=500) String label,
            @NotBlank @Size(max=2048) @Pattern(regexp="https?://[^\\s]+") String url) {}
}
