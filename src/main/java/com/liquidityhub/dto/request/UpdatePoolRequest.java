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
 * Payload for updating a pool structure's mutable attributes. The header
 * account and currency are immutable once the pool is created.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdatePoolRequest {

    @NotBlank(message = "Pool name is required")
    @Size(max = 200, message = "Pool name must not exceed 200 characters")
    private String poolName;

    @NotNull(message = "Pool type is required")
    private PoolType poolType;

    @NotNull(message = "Sweep frequency is required")
    private SweepFrequency sweepFrequency;
}
