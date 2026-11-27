package com.liquidityhub.repository;

import com.liquidityhub.entity.SweepExecution;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link SweepExecution} aggregates.
 */
@Repository
public interface SweepExecutionRepository extends JpaRepository<SweepExecution, Long> {

    Page<SweepExecution> findByPool_PoolId(Long poolId, Pageable pageable);
}
