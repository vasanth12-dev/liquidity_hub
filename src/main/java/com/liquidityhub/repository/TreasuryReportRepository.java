package com.liquidityhub.repository;

import com.liquidityhub.entity.TreasuryReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link TreasuryReport} aggregates.
 */
@Repository
public interface TreasuryReportRepository extends JpaRepository<TreasuryReport, Long> {
}
