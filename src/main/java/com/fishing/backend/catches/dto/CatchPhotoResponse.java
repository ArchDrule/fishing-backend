package com.fishing.backend.catches.dto;

import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.UUID;

public record CatchPhotoResponse(UUID id, String contentType, long sizeBytes,
                                 Integer width, Integer height, @JsonFormat(shape = JsonFormat.Shape.STRING) Instant createdAt) {}
