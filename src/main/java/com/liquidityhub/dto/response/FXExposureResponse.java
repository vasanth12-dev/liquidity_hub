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
 * Net cash exposure by currency for a given date.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FXExposureResponse {

    private LocalDate asOfDate;
    private int currencyCount;
    private Map<String, BigDecimal> exposureByCurrency;
}
