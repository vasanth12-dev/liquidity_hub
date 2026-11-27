package com.liquidityhub.service;

import com.liquidityhub.dto.request.AddMemberRequest;
import com.liquidityhub.dto.request.CreatePoolRequest;
import com.liquidityhub.dto.request.UpdateMemberRequest;
import com.liquidityhub.dto.request.UpdatePoolRequest;
import com.liquidityhub.dto.response.MembershipResponse;
import com.liquidityhub.dto.response.PoolDetailResponse;
import com.liquidityhub.dto.response.PoolResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Pool structure and membership administration operations.
 */
public interface PoolService {

    Page<PoolResponse> getAllPools(Pageable pageable);

    PoolDetailResponse getPoolById(Long poolId);

    PoolResponse createPool(CreatePoolRequest request);

    PoolResponse updatePool(Long poolId, UpdatePoolRequest request);

    void suspendPool(Long poolId);

    MembershipResponse addMember(Long poolId, AddMemberRequest request);

    MembershipResponse updateMember(Long poolId, Long membershipId, UpdateMemberRequest request);

    void removeMember(Long poolId, Long membershipId);
}
