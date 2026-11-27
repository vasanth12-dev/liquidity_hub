package com.liquidityhub.mapper;

import com.liquidityhub.dto.response.RolloverResponse;
import com.liquidityhub.entity.Placement;
import com.liquidityhub.entity.PlacementRollover;
import com.liquidityhub.entity.User;
import org.springframework.stereotype.Component;

/**
 * Manual mapper between {@link PlacementRollover} and its response DTO.
 */
@Component
public class RolloverMapper {

    public RolloverResponse toResponse(PlacementRollover rollover) {
        if (rollover == null) {
            return null;
        }
        Placement placement = rollover.getPlacement();
        Placement newPlacement = rollover.getNewPlacement();
        User authorisedBy = rollover.getAuthorisedBy();
        return RolloverResponse.builder()
                .rolloverId(rollover.getRolloverId())
                .placementId(placement != null ? placement.getPlacementId() : null)
                .newPlacementId(newPlacement != null ? newPlacement.getPlacementId() : null)
                .rolloverDate(rollover.getRolloverDate())
                .newPrincipal(rollover.getNewPrincipal())
                .newInterestRate(rollover.getNewInterestRate())
                .newMaturityDate(rollover.getNewMaturityDate())
                .authorisedById(authorisedBy != null ? authorisedBy.getUserId() : null)
                .authorisedByName(authorisedBy != null ? authorisedBy.getName() : null)
                .status(rollover.getStatus())
                .createdAt(rollover.getCreatedAt())
                .updatedAt(rollover.getUpdatedAt())
                .build();
    }
}
