package com.fishing.backend.fish;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/v1/fish-species")
@RequiredArgsConstructor
@Tag(name = "Справочник рыб")
public class FishSpeciesController {
    private final FishSpeciesRepository repository;

    @GetMapping
    @Operation(summary = "Получить виды рыб с идентификаторами для создания уловов")
    public List<FishSpeciesItem> getAll() {
        return repository.findAll();
    }
}
