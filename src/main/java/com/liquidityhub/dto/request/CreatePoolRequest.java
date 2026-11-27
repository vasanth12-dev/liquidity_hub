package com.liquidityhub.dto.request;

import com.liquidityhub.entity.enums.PoolType;
import com.liquidityhub.entity.enums.SweepFrequency;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Payload for creating a new pool structure.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreatePoolRequest {

    @NotBlank(message = "Pool name is required")
    @Size(max = 200, message = "Pool name must not exceed 200 characters")
    private String poolName;

    @NotNull(message = "Pool type is required")
    private PoolType poolType;

    @NotNull(message = "Header account id is required")
    private Long headerAccountId;

    @NotBlank(message = "Currency is required")
    @Size(min = 3, max = 5, message = "Currency must be a 3-5 character ISO code")
    private String currency;

    @NotNull(message = "Sweep frequency is required")
    private SweepFrequency sweepFrequency;
}
