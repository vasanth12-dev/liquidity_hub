package com.liquidityhub.repository;

import com.liquidityhub.entity.PaymentInstruction;
import com.liquidityhub.entity.enums.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/**
 * Data access for {@link PaymentInstruction} aggregates.
 */
@Repository
public interface PaymentInstructionRepository extends JpaRepository<PaymentInstruction, Long> {

    Page<PaymentInstruction> findByStatus(PaymentStatus status, Pageable pageable);

    Page<PaymentInstruction> findByPayingEntity_EntityId(Long entityId, Pageable pageable);

    long countByStatus(PaymentStatus status);

    List<PaymentInstruction> findByPaymentDateBetween(LocalDate from, LocalDate to);
}
