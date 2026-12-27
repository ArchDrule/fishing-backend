package com.fishing.backend.catches.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.AccessLevel;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

/** Jackson вызывает setter даже для явного null; отсутствие поля отличаем от очистки. */
@Getter
public class UpdateCatchRequest {
    @Getter(AccessLevel.NONE)
    private final Set<String> provided = new HashSet<>();

    @Positive(message = "Некорректный ID водоёма.")
    private Long waterBodyId;
    @Positive(message = "Некорректный ID вида рыбы.")
    private Long speciesId;
    private Instant caughtAt;
    @Positive(message = "Вес должен быть положительным целым числом.")
    private Integer weightG;
    @DecimalMin(value = "0.1", message = "Длина должна быть не менее 0,1 см.")
    @Digits(integer = 4, fraction = 1, message = "Длина — до 9999,9 см, один знак после запятой.")
    private BigDecimal lengthCm;
    @Size(max = 200, message = "Допустимо не более 200 символов.")
    private String bait;
    @Size(max = 200, message = "Допустимо не более 200 символов.")
    private String rig;
    private String notes;
    @Pattern(regexp = "PRIVATE|PUBLIC", message = "Некорректная видимость улова.")
    private String visibility;
    @Size(max = 16384, message = "Слишком большой снимок погоды.")
    private String weather;

    public boolean has(String name) { return provided.contains(name); }
    public boolean hasChanges() { return !provided.isEmpty(); }
    public void setWaterBodyId(Long value) { provided.add("waterBodyId"); waterBodyId = value; }
    public void setSpeciesId(Long value) { provided.add("speciesId"); speciesId = value; }
    public void setCaughtAt(Instant value) { provided.add("caughtAt"); caughtAt = value; }
    public void setWeightG(Integer value) { provided.add("weightG"); weightG = value; }
    public void setLengthCm(BigDecimal value) { provided.add("lengthCm"); lengthCm = value; }
    public void setBait(String value) { provided.add("bait"); bait = value; }
    public void setRig(String value) { provided.add("rig"); rig = value; }
    public void setNotes(String value) { provided.add("notes"); notes = value; }
    public void setVisibility(String value) { provided.add("visibility"); visibility = value; }
    public void setWeather(String value) { provided.add("weather"); weather = value; }
}
