package com.fishing.backend.catches.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreateCatchRequest(
        UUID id,
        @Positive(message = "Некорректный ID водоёма.") Long waterBodyId,
        @NotNull(message = "Выберите вид рыбы.")
        @Positive(message = "Некорректный ID вида рыбы.") Long speciesId,
        @NotNull(message = "Укажите время улова.") Instant caughtAt,
        @Positive(message = "Вес должен быть положительным целым числом.") Integer weightG,
        @DecimalMin(value = "0.1", message = "Длина должна быть не менее 0,1 см.")
        @Digits(integer = 4, fraction = 1, message = "Длина — до 9999,9 см, один знак после запятой.") BigDecimal lengthCm,
        @Size(max = 200, message = "Допустимо не более 200 символов.") String bait,
        @Size(max = 200, message = "Допустимо не более 200 символов.") String rig,
        String notes,
        @Pattern(regexp = "PRIVATE|PUBLIC", message = "Некорректная видимость улова.") String visibility,
        @Size(max = 16384, message = "Слишком большой снимок погоды.") String weather
) {}
