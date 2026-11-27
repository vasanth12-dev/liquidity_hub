package com.liquidityhub.repository;

import com.liquidityhub.entity.IntercompanyLoan;
import com.liquidityhub.entity.enums.LoanStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * Data access for {@link IntercompanyLoan} aggregates.
 */
@Repository
public interface IntercompanyLoanRepository extends JpaRepository<IntercompanyLoan, Long> {

    List<IntercompanyLoan> findByStatusIn(Collection<LoanStatus> statuses);

    Page<IntercompanyLoan> findByLenderEntity_EntityIdOrBorrowerEntity_EntityId(
            Long lenderEntityId, Long borrowerEntityId, Pageable pageable);
}
