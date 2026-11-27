package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.InterestBasis;
import com.liquidityhub.entity.enums.PlacementType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Payload for creating a new placement. The expected interest is computed
 * server-side and is never supplied by the client.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreatePlacementRequest {

    @NotNull(message = "Entity id is required")
    private Long entityId;

    @NotNull(message = "Bank account id is required")
    private Long bankAccountId;

    @NotNull(message = "Placement type is required")
    private PlacementType placementType;

    @NotNull(message = "Principal is required")
    @Positive(message = "Principal must be positive")
    private BigDecimal principal;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 5, message = "Currency must be a 3-5 character ISO code")
    private String currency;

    @NotNull(message = "Interest rate is required")
    @Positive(message = "Interest rate must be positive")
    @DecimalMax(value = "100.0", message = "Interest rate cannot exceed 100%")
    private BigDecimal interestRate;

    @NotNull(message = "Interest basis is required")
    private InterestBasis interestBasis;

    @NotNull(message = "Placement date is required")
    private LocalDate placementDate;

    @NotNull(message = "Maturity date is required")
    private LocalDate maturityDate;
}
