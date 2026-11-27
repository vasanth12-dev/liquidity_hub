package com.liquidityhub.repository;

import com.liquidityhub.entity.BankAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Data access for {@link BankAccount} aggregates.
 */
@Repository
public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

    boolean existsByAccountNumberAndCurrency(String accountNumber, String currency);

    Page<BankAccount> findByEntity_EntityId(Long entityId, Pageable pageable);
}
