package com.liquidityhub.service;

import com.liquidityhub.dto.response.DashboardResponse;
import com.liquidityhub.dto.response.FXExposureResponse;
import com.liquidityhub.dto.response.IdleCashResponse;
import com.liquidityhub.dto.response.MaturityLadderResponse;
import com.liquidityhub.dto.response.PaymentVolumeResponse;
import com.liquidityhub.dto.response.PoolUtilResponse;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only treasury analytics computations.
 */
public interface AnalyticsService {

    DashboardResponse getDashboard(Long entityId, LocalDate date);

    MaturityLadderResponse getPlacementLadder();

    List<PoolUtilResponse> getPoolUtilisation();

    IdleCashResponse getIdleCash(Long entityId, LocalDate date);

    FXExposureResponse getFxExposure(LocalDate date);

    PaymentVolumeResponse getPaymentVolume(LocalDate from, LocalDate to);
}
