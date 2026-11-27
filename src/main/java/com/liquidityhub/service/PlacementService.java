package com.liquidityhub.service;

import com.liquidityhub.dto.request.CreatePlacementRequest;
import com.liquidityhub.dto.request.CreateRolloverRequest;
import com.liquidityhub.dto.response.MaturityLadderResponse;
import com.liquidityhub.dto.response.PlacementResponse;
import com.liquidityhub.dto.response.RolloverResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Placement and rollover operations.
 */
public interface PlacementService {

    PlacementResponse createPlacement(CreatePlacementRequest request);

    PlacementResponse approvePlacement(Long placementId);

    PlacementResponse withdrawPlacement(Long placementId);

    Page<PlacementResponse> getAllPlacements(Pageable pageable);

    PlacementResponse getPlacementById(Long placementId);

    MaturityLadderResponse getMaturityLadder();

    RolloverResponse createRollover(Long placementId, CreateRolloverRequest request);

    RolloverResponse approveRollover(Long rolloverId);
}
