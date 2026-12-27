package com.fishing.backend.waterbody.dto;

import com.fishing.backend.waterbody.WaterType;

import java.util.List;

// Достаточно для подсказки поиска, перемещения карты и выбора карточки.
public record WaterBodySearchItem(
        Long id, String name, WaterType waterType, double lat, double lon,
        String district, List<String> fish) {
}
