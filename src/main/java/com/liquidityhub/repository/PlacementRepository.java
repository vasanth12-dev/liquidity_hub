package com.liquidityhub.repository;

import com.liquidityhub.entity.Placement;
import com.liquidityhub.entity.enums.PlacementStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Data access for {@link Placement} aggregates.
 */
@Repository
public interface PlacementRepository extends JpaRepository<Placement, Long> {

    List<Placement> findByStatus(PlacementStatus status);

    Page<Placement> findByEntity_EntityId(Long entityId, Pageable pageable);
}
