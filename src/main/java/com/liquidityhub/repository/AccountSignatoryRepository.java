package com.liquidityhub.repository;

import com.liquidityhub.entity.AccountSignatory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Data access for {@link AccountSignatory} mandates.
 */
@Repository
public interface AccountSignatoryRepository extends JpaRepository<AccountSignatory, Long> {

    List<AccountSignatory> findByAccount_AccountId(Long accountId);
}
