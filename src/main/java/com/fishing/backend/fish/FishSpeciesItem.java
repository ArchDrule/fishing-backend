package com.fishing.backend.fish;
import java.math.BigDecimal;
public record FishSpeciesItem(Long id, String nameRu, String nameLat, BigDecimal minCatchSizeCm,
                              boolean isProtected, String releaseAdvice) {}
