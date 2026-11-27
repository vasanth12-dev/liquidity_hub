package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.ReportType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Payload for generating a treasury report over a period.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GenerateTreasuryReportRequest {

    @NotNull(message = "Report type is required")
    private ReportType reportType;

    @NotBlank(message = "Scope type is required")
    @Size(max = 20, message = "Scope type must not exceed 20 characters")
    private String scopeType;

    @Size(max = 200, message = "Entity scope must not exceed 200 characters")
    private String entityScope;

    @NotNull(message = "Period from is required")
    private LocalDate periodFrom;

    @NotNull(message = "Period to is required")
    private LocalDate periodTo;
}
