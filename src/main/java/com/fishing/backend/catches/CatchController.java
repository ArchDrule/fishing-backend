package com.fishing.backend.catches;

import com.fishing.backend.catches.dto.*;
import com.fishing.backend.common.FieldValidationException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/catches")
@RequiredArgsConstructor
@Tag(name = "Уловы", description = "Создание, просмотр, изменение и мягкое удаление уловов")
@SecurityRequirement(name = "bearerAuth")
public class CatchController {
    private final CatchService catchService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Создать улов с одной обязательной фотографией",
            description = "Part data: application/json; part photo: JPEG или PNG, до 10 МБ.")
    public CatchResponse create(@Valid @RequestPart("data") CreateCatchRequest req,
            @RequestPart(value = "photo", required = false) List<MultipartFile> photos,
            @RequestParam(defaultValue="false") boolean useExif,
            @AuthenticationPrincipal Jwt jwt) {
        return catchService.create(req, singlePhoto(photos), userId(jwt), useExif);
    }

    // Give older JSON clients a meaningful validation error rather than saving a photo-less catch.
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(hidden = true)
    public CatchResponse createWithoutPhoto(@Valid @RequestBody CreateCatchRequest req) {
        throw new FieldValidationException("photo", "Добавьте фотографию улова (multipart/form-data).");
    }

    @GetMapping("/{id}")
    @Operation(summary = "Получить активный улов по ID (только владелец)")
    public CatchResponse getById(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return catchService.getById(id, userId(jwt));
    }

    @GetMapping
    @Operation(summary = "История активных уловов текущего пользователя",
            description = "Необязательный waterBodyId фильтрует историю по водоёму.")
    public List<CatchResponse> getAll(@RequestParam(required = false) Long waterBodyId,
            @AuthenticationPrincipal Jwt jwt) {
        return catchService.getAll(userId(jwt), waterBodyId);
    }

    @GetMapping("/search")
    @Operation(summary = "Поиск по личному дневнику уловов с пагинацией")
    public CatchSearchResponse search(@Valid @ModelAttribute CatchFilterRequest filter,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="20") int size,
            @AuthenticationPrincipal Jwt jwt) {
        return catchService.search(userId(jwt), filter, page, size);
    }

    @GetMapping("/{id}/photo")
    @Operation(summary = "Получить фотографию активного улова (только владелец)")
    public ResponseEntity<byte[]> getPhoto(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        var photo = catchService.getPhoto(id, userId(jwt));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.contentType()))
                .contentLength(photo.bytes().length)
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(photo.bytes());
    }

    @PatchMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Изменить поля улова, сохранив текущее фото")
    public CatchResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateCatchRequest req,
            @AuthenticationPrincipal Jwt jwt) {
        return catchService.update(id, req, null, userId(jwt));
    }

    @PatchMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Изменить поля и/или заменить фотографию",
            description = "Part data: application/json; part photo: новое изображение. Старое фото удаляется атомарно.")
    public CatchResponse updateWithPhoto(@PathVariable UUID id, @Valid @RequestPart("data") UpdateCatchRequest req,
            @RequestPart(value = "photo", required = false) List<MultipartFile> photos,
            @AuthenticationPrincipal Jwt jwt) {
        return catchService.update(id, req, singlePhoto(photos), userId(jwt));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Мягко удалить улов и удалить его фотографию")
    public void delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        catchService.delete(id, userId(jwt));
    }

    private MultipartFile singlePhoto(List<MultipartFile> photos) {
        if (photos == null || photos.isEmpty()) return null;
        if (photos.size() != 1) throw new FieldValidationException("photo", "Можно загрузить только одно фото.");
        return photos.getFirst();
    }

    private UUID userId(Jwt jwt) {
        return UUID.fromString(Objects.requireNonNull(jwt.getSubject()));
    }
}
