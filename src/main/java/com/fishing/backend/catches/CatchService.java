package com.fishing.backend.catches;

import com.fishing.backend.catches.dto.*;
import com.fishing.backend.common.FieldValidationException;
import com.fishing.backend.fish.FishSpeciesItem;
import com.fishing.backend.fish.FishSpeciesRepository;
import com.fishing.backend.waterbody.WaterBodyRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CatchService {
    private final CatchRepository catchRepo;
    private final CatchPhotoRepository photoRepo;
    private final FishSpeciesRepository fishRepo;
    private final WaterBodyRepository waterRepo;
    private final EntityManager entityManager;
    private final ObjectMapper objectMapper;
    private final com.fishing.backend.analytics.AnalyticsService analytics;

    @Transactional
    public CatchResponse create(CreateCatchRequest req, MultipartFile file, UUID userId, boolean useExif) {
        validateSpecies(req.speciesId());
        validateWaterBody(req.waterBodyId());
        validateWeather(req.weather());
        if (req.caughtAt() == null) throw new FieldValidationException("caughtAt", "Укажите время улова.");
        PhotoValidator.ValidatedPhoto photo = PhotoValidator.validate(file);
        PhotoMetadata metadata = PhotoMetadata.read(photo.bytes());
        photo = PhotoSanitizer.sanitize(photo, metadata.orientation());
        // Optional idempotency key is accepted only for an active catch of the same owner.
        if (req.id() != null) {
            Optional<CatchEntity> existing = catchRepo.findById(req.id());
            if (existing.isPresent()) {
                CatchEntity entity = existing.get();
                checkActiveOwner(entity, userId);
                CatchResponse previous = toResponse(entity);
                if (previous.photo() == null || previous.speciesId() == null)
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Дополните ранее сохранённый улов через PATCH.");
                return previous;
            }
        }

        CatchEntity entity = new CatchEntity();
        entity.setId(req.id() != null ? req.id() : UUID.randomUUID());
        entity.setUserId(userId);
        entity.setWaterBodyId(req.waterBodyId());
        entity.setSpeciesId(req.speciesId());
        entity.setCaughtAt(req.caughtAt());
        entity.setWeightG(req.weightG());
        entity.setLengthCm(req.lengthCm());
        entity.setBait(req.bait());
        entity.setRig(req.rig());
        entity.setNotes(req.notes());
        entity.setVisibility(req.visibility() != null ? req.visibility() : "PRIVATE");
        entity.setWeather(req.weather());
        // EXIF is opt-in. Never replace the explicitly selected water body.
        if (useExif) {
            if (metadata.location()!=null) {
                entity.setLocation(metadata.location());
                if (entity.getWaterBodyId()==null) {
                    waterRepo.findNearestPublished(metadata.location().getY(), metadata.location().getX())
                            .ifPresent(water -> entity.setWaterBodyId(water.getId()));
                    // No weather was collected for an explicitly selected location in this case.
                    entity.setWeather(null);
                }
            }
            if (metadata.takenAt()!=null && !metadata.takenAt().equals(req.caughtAt())) {
                entity.setCaughtAt(metadata.takenAt());
                // Do not attribute present-day weather to an historical photograph.
                if (java.time.Duration.between(metadata.takenAt(), req.caughtAt()).abs().toMinutes() >= 60)
                    entity.setWeather(null);
            }
        }

        // Persist assigned UUID instead of merge (which is ambiguous for an assigned id).
        entityManager.persist(entity);
        entityManager.flush();
        photoRepo.replace(entity.getId(), photo);
        analytics.recordCreation(userId, entity.getWaterBodyId());
        entityManager.refresh(entity);
        return toResponse(entity);
    }

    @Transactional(readOnly = true)
    public CatchResponse getById(UUID id, UUID userId) {
        return toResponse(findActiveOwner(id, userId, false));
    }

    @Transactional(readOnly = true)
    public List<CatchResponse> getAll(UUID userId, Long waterBodyId) {
        if (waterBodyId != null && waterBodyId <= 0)
            throw new FieldValidationException("waterBodyId", "Некорректный ID водоёма.");
        List<CatchEntity> entities = waterBodyId == null
                ? catchRepo.findByUserIdAndDeletedAtIsNullOrderByCaughtAtDesc(userId)
                : catchRepo.findByUserIdAndWaterBodyIdAndDeletedAtIsNullOrderByCaughtAtDesc(userId, waterBodyId);
        return toResponses(entities);
    }

    @Transactional(readOnly = true)
    public CatchSearchResponse search(UUID userId, CatchFilterRequest filter, int page, int size) {
        if (page < 0 || page > 1_000_000 || size < 1 || size > 100)
            throw new FieldValidationException("page", "page от 0 до 1 000 000, size от 1 до 100.");
        var pageable = org.springframework.data.domain.PageRequest.of(page, size,
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC,
                        "caughtAt", "createdAt", "id"));
        var result = catchRepo.findAll(CatchSpecification.filter(userId, filter), pageable);
        return new CatchSearchResponse(toResponses(result.getContent()), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages(), result.isFirst(), result.isLast());
    }

    @Transactional(readOnly = true)
    public CatchPhotoRepository.StoredPhoto getPhoto(UUID id, UUID userId) {
        findActiveOwner(id, userId, false);
        return photoRepo.findContent(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Фото не найдено."));
    }

    @Transactional
    public CatchResponse update(UUID id, UpdateCatchRequest req, MultipartFile file, UUID userId) {
        CatchEntity entity = findActiveOwner(id, userId, true);
        Long speciesId = req.has("speciesId") ? req.getSpeciesId() : entity.getSpeciesId();
        validateSpecies(speciesId);
        if (req.has("waterBodyId")) validateWaterBody(req.getWaterBodyId());
        if (req.has("weather")) validateWeather(req.getWeather());
        if (req.has("caughtAt") && req.getCaughtAt() == null)
            throw new FieldValidationException("caughtAt", "Укажите время улова.");
        if (req.has("visibility") && req.getVisibility() == null)
            throw new FieldValidationException("visibility", "Укажите видимость улова.");

        // Legacy rows remain readable, but they must acquire a valid photo on their next edit.
        PhotoValidator.ValidatedPhoto replacement = file != null ? PhotoValidator.validate(file) : null;
        if (replacement == null && !photoRepo.findMetadata(List.of(id)).containsKey(id))
            throw new FieldValidationException("photo", "Добавьте фотографию улова.");

        if (req.has("waterBodyId")) entity.setWaterBodyId(req.getWaterBodyId());
        if (req.has("speciesId")) {
            entity.setSpeciesId(req.getSpeciesId());
            entity.setSpeciesSource("USER");
            entity.setAiConfidence(null);
        }
        if (req.has("caughtAt")) entity.setCaughtAt(req.getCaughtAt());
        if (req.has("weightG")) entity.setWeightG(req.getWeightG());
        if (req.has("lengthCm")) entity.setLengthCm(req.getLengthCm());
        if (req.has("bait")) entity.setBait(req.getBait());
        if (req.has("rig")) entity.setRig(req.getRig());
        if (req.has("notes")) entity.setNotes(req.getNotes());
        if (req.has("visibility")) entity.setVisibility(req.getVisibility());
        if (req.has("weather")) entity.setWeather(req.getWeather());

        if (replacement != null) {
            var metadata = PhotoMetadata.read(replacement.bytes());
            photoRepo.replace(id, PhotoSanitizer.sanitize(replacement, metadata.orientation()));
        }
        if (req.hasChanges() || replacement != null) {
            // Even replacing only a photo must advance the catch's updatedAt.
            entity.setUpdatedAt(Instant.now());
            entityManager.flush();
            entityManager.refresh(entity);
        }
        return toResponse(entity);
    }

    @Transactional
    public void delete(UUID id, UUID userId) {
        CatchEntity entity = findActiveOwner(id, userId, true);
        entity.setDeletedAt(Instant.now());
        // Soft-delete the record; release the private photo bytes in the same transaction.
        photoRepo.delete(id);
        entityManager.flush();
    }

    private CatchEntity findActiveOwner(UUID id, UUID userId, boolean forUpdate) {
        CatchEntity entity = (forUpdate ? catchRepo.findActiveForUpdate(id)
                : catchRepo.findByIdAndDeletedAtIsNull(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Улов не найден."));
        checkActiveOwner(entity, userId);
        return entity;
    }

    private void checkActiveOwner(CatchEntity entity, UUID userId) {
        if (entity.getDeletedAt() != null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Улов не найден.");
        if (!entity.getUserId().equals(userId))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к этому улову.");
    }

    private void validateSpecies(Long id) {
        if (id == null) throw new FieldValidationException("speciesId", "Выберите вид рыбы.");
        if (id <= 0 || !fishRepo.exists(id))
            throw new FieldValidationException("speciesId", "Вид рыбы не найден в справочнике.");
    }

    private void validateWaterBody(Long id) {
        if (id != null && (id <= 0 || !waterRepo.existsById(id)))
            throw new FieldValidationException("waterBodyId", "Водоём не найден.");
    }

    private void validateWeather(String weather) {
        if (weather == null) return;
        try {
            var json = objectMapper.readTree(weather);
            if (json == null || !json.isObject()) throw new IllegalArgumentException();
        } catch (Exception ex) {
            throw new FieldValidationException("weather", "Погода должна быть JSON-объектом в строке.");
        }
    }

    private CatchResponse toResponse(CatchEntity entity) {
        return toResponses(List.of(entity)).getFirst();
    }

    private List<CatchResponse> toResponses(List<CatchEntity> entities) {
        if (entities.isEmpty()) return List.of();
        Map<UUID, CatchPhotoResponse> photos = photoRepo.findMetadata(
                entities.stream().map(CatchEntity::getId).toList());
        Map<Long, String> species = fishRepo.findAll().stream()
                .collect(Collectors.toMap(FishSpeciesItem::id, FishSpeciesItem::nameRu));
        return entities.stream().map(entity -> new CatchResponse(
                entity.getId(), entity.getUserId(), entity.getWaterBodyId(), entity.getSpeciesId(),
                entity.getSpeciesId() == null ? null : species.get(entity.getSpeciesId()), entity.getSpeciesSource(),
                entity.getCaughtAt(), entity.getWeightG(), entity.getLengthCm(),
                entity.getBait(), entity.getRig(), entity.getNotes(), entity.getVisibility(),
                entity.getWeather(), entity.getCreatedAt(), entity.getUpdatedAt(), photos.get(entity.getId())
        )).toList();
    }
}
