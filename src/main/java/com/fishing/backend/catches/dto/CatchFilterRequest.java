package com.fishing.backend.catches.dto;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;
public record CatchFilterRequest(
        @Positive Long waterBodyId, @Positive Long speciesId, @Size(max=200) String bait,
        @Pattern(regexp="(?i)winter|spring|summer|autumn") String season,
        @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate aroundDate,
        @Min(0) @Max(366) Integer windowDays) {}
