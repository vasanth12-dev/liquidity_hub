package com.liquidityhub.repository;

import com.liquidityhub.entity.IntercompanyInterest;
import com.liquidityhub.entity.enums.InterestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Data access for {@link IntercompanyInterest} aggregates.
 */
@Repository
public interface IntercompanyInterestRepository extends JpaRepository<IntercompanyInterest, Long> {

    Page<IntercompanyInterest> findByLoan_LoanId(Long loanId, Pageable pageable);

    List<IntercompanyInterest> findByLoan_LoanId(Long loanId);

    boolean existsByLoan_LoanIdAndAccrualPeriod(Long loanId, String accrualPeriod);

    List<IntercompanyInterest> findByStatus(InterestStatus status);
}
