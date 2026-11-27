package com.liquidityhub.repository;

import com.liquidityhub.entity.PoolStructure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link PoolStructure} aggregates.
 */
@Repository
public interface PoolStructureRepository extends JpaRepository<PoolStructure, Long> {

    boolean existsByPoolNameIgnoreCase(String poolName);
}
