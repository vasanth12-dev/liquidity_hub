package com.liquidityhub.repository;

import com.liquidityhub.entity.ConsolidatedCashReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link ConsolidatedCashReport} aggregates.
 */
@Repository
public interface ConsolidatedCashReportRepository extends JpaRepository<ConsolidatedCashReport, Long> {
}
