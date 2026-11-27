package com.liquidityhub.service;

import com.liquidityhub.dto.request.CreatePositionRequest;
import com.liquidityhub.dto.request.UpdatePositionRequest;
import com.liquidityhub.dto.response.PositionResponse;
import com.liquidityhub.dto.response.PositionSummaryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;

/**
 * Daily cash position operations.
 */
public interface PositionService {

    PositionResponse createPosition(CreatePositionRequest request);

    PositionResponse updatePosition(Long positionId, UpdatePositionRequest request);

    PositionResponse confirmPosition(Long positionId);

    Page<PositionResponse> getAllPositions(Pageable pageable);

    PositionResponse getPositionById(Long positionId);

    PositionSummaryResponse getSummary(LocalDate date, Long entityId);
}
