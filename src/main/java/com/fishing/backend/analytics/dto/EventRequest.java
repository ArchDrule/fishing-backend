package com.fishing.backend.analytics.dto;
import com.fishing.backend.analytics.EventType;
import jakarta.validation.constraints.*;
public record EventRequest(@NotNull EventType eventType, @Size(max=64) String sessionId,
        @Positive Long waterBodyId, @Size(max=4096) String properties) {}
