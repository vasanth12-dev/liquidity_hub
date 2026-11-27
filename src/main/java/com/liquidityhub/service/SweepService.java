package com.liquidityhub.service;

import com.liquidityhub.dto.response.SweepResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Pool sweep execution operations.
 */
public interface SweepService {

    SweepResponse executeSweep(Long poolId);

    Page<SweepResponse> getSweeps(Long poolId, Pageable pageable);
}
