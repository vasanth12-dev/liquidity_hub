package com.liquidityhub.repository;

import com.liquidityhub.entity.PlacementRollover;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link PlacementRollover} aggregates.
 */
@Repository
public interface PlacementRolloverRepository extends JpaRepository<PlacementRollover, Long> {
}
