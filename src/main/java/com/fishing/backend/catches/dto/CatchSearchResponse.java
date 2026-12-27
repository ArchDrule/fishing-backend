package com.fishing.backend.catches.dto;
import java.util.List;
public record CatchSearchResponse(List<CatchResponse> content, int number, int size,
        long totalElements, int totalPages, boolean first, boolean last) {}
