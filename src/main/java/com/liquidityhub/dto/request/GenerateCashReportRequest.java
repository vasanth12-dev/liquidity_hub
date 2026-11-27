package com.liquidityhub.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

/**
 * Payload for generating a consolidated cash report. The {@code scopeType}
 * must be one of ALL, ENTITY, REGION or CURRENCY.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GenerateCashReportRequest {

    @NotNull(message = "Report date is required")
    private LocalDate reportDate;

    @NotBlank(message = "Scope type is required")
    @Size(max = 20, message = "Scope type must not exceed 20 characters")
    private String scopeType;

    @NotBlank(message = "Entity scope is required")
    @Size(max = 200, message = "Entity scope must not exceed 200 characters")
    private String entityScope;
}
