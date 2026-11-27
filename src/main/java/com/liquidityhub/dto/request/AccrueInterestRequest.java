package com.liquidityhub.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Payload for accruing interest for a loan period (format {@code YYYY-MM}).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AccrueInterestRequest {

    @NotBlank(message = "Accrual period is required")
    @Pattern(regexp = "\\d{4}-\\d{2}", message = "Accrual period must be in the format YYYY-MM")
    private String accrualPeriod;
}
