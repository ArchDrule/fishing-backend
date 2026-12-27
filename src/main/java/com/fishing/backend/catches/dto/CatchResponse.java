package com.fishing.backend.catches.dto;

import java.math.BigDecimal;
import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.UUID;

public record CatchResponse(
        UUID id,
        UUID userId,
        Long waterBodyId,
        Long speciesId,
        String speciesName,
        String speciesSource,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant caughtAt,
        Integer weightG,
        BigDecimal lengthCm,
        String bait,
        String rig,
        String notes,
        String visibility,
        String weather,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant createdAt,
        @JsonFormat(shape = JsonFormat.Shape.STRING) Instant updatedAt,
        CatchPhotoResponse photo
) {}
