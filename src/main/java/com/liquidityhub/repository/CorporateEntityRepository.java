package com.liquidityhub.repository;

import com.liquidityhub.entity.CorporateEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Data access for {@link CorporateEntity} aggregates.
 */
@Repository
public interface CorporateEntityRepository extends JpaRepository<CorporateEntity, Long> {

    List<CorporateEntity> findByParentEntity_EntityId(Long parentEntityId);

    boolean existsByEntityNameIgnoreCase(String entityName);
}
