package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.EntityStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/**
 * Corporate legal entity within the group hierarchy. Supports a self-referencing
 * parent relationship to model holding/subsidiary structures.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "corporate_entities")
public class CorporateEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "entity_id")
    private Long entityId;

    @Column(name = "entity_name", nullable = false, length = 200)
    private String entityName;

    @Column(name = "registration_number", length = 100)
    private String registrationNumber;

    @Column(name = "country", nullable = false, length = 5)
    private String country;

    @Column(name = "currency", nullable = false, length = 5)
    private String currency;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_entity_id")
    private CorporateEntity parentEntity;

    @Builder.Default
    @OneToMany(mappedBy = "parentEntity", fetch = FetchType.LAZY)
    private List<CorporateEntity> children = new ArrayList<>();

    @Column(name = "treasury_region_id", length = 50)
    private String treasuryRegionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EntityStatus status;
}
