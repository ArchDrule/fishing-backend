package com.fishing.backend.catches;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CatchRepository extends JpaRepository<CatchEntity, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<CatchEntity> {
    List<CatchEntity> findByUserIdAndDeletedAtIsNullOrderByCaughtAtDesc(UUID userId);
    List<CatchEntity> findByUserIdAndWaterBodyIdAndDeletedAtIsNullOrderByCaughtAtDesc(UUID userId, Long waterBodyId);
    Optional<CatchEntity> findByIdAndDeletedAtIsNull(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CatchEntity c where c.id = :id and c.deletedAt is null")
    Optional<CatchEntity> findActiveForUpdate(@Param("id") UUID id);
}
