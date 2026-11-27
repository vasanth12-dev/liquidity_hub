package com.liquidityhub.dto.response;

import com.liquidityhub.entity.enums.PositionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Read-only projection of a {@code DailyPosition}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PositionResponse {

    private Long positionId;
    private Long accountId;
    private String accountNumber;
    private Long entityId;
    private String entityName;
    private LocalDate positionDate;
    private String currency;
    private BigDecimal openingBalance;
    private BigDecimal totalCredits;
    private BigDecimal totalDebits;
    private BigDecimal closingBalance;
    private PositionStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
