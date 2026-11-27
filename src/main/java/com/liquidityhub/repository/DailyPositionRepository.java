package com.liquidityhub.repository;

import com.liquidityhub.entity.DailyPosition;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Data access for {@link DailyPosition} aggregates.
 */
@Repository
public interface DailyPositionRepository extends JpaRepository<DailyPosition, Long> {

    Optional<DailyPosition> findByAccount_AccountIdAndPositionDate(Long accountId, LocalDate positionDate);

    boolean existsByAccount_AccountIdAndPositionDate(Long accountId, LocalDate positionDate);

    List<DailyPosition> findByPositionDate(LocalDate positionDate);

    List<DailyPosition> findByEntity_EntityIdAndPositionDate(Long entityId, LocalDate positionDate);

    Page<DailyPosition> findByEntity_EntityId(Long entityId, Pageable pageable);
}
