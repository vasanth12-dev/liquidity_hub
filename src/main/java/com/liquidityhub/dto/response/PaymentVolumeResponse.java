package com.liquidityhub.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Payment volume analysis over a period.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentVolumeResponse {

    private LocalDate periodFrom;
    private LocalDate periodTo;
    private long totalCount;
    private BigDecimal totalAmount;
    private Map<String, Long> countByStatus;
    private Map<String, BigDecimal> amountByCurrency;
}
