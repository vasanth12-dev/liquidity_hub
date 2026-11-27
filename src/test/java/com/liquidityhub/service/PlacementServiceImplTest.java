package com.liquidityhub.service;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.dto.request.CreatePlacementRequest;
import com.liquidityhub.dto.response.PlacementResponse;
import com.liquidityhub.entity.BankAccount;
import com.liquidityhub.entity.CorporateEntity;
import com.liquidityhub.entity.Placement;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.InterestBasis;
import com.liquidityhub.entity.enums.PlacementStatus;
import com.liquidityhub.entity.enums.PlacementType;
import com.liquidityhub.exception.BusinessRuleViolationException;
import com.liquidityhub.exception.InvalidStatusTransitionException;
import com.liquidityhub.exception.MakerCheckerViolationException;
import com.liquidityhub.mapper.PlacementMapper;
import com.liquidityhub.mapper.RolloverMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.PlacementRepository;
import com.liquidityhub.repository.PlacementRolloverRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.service.impl.PlacementServiceImpl;
import com.liquidityhub.util.SecurityUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlacementServiceImplTest {

    @Mock
    private PlacementRepository placementRepository;
    @Mock
    private PlacementRolloverRepository rolloverRepository;
    @Mock
    private CorporateEntityRepository entityRepository;
    @Mock
    private BankAccountRepository accountRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PlacementMapper placementMapper;
    @Mock
    private RolloverMapper rolloverMapper;
    @Mock
    private AuditService auditService;

    @InjectMocks
    private PlacementServiceImpl placementService;

    private CreatePlacementRequest validCreateRequest() {
        CreatePlacementRequest request = new CreatePlacementRequest();
        request.setEntityId(1L);
        request.setBankAccountId(2L);
        request.setPlacementType(PlacementType.FIXED_DEPOSIT);
        request.setPrincipal(new BigDecimal("1000000.0000"));
        request.setCurrency("USD");
        request.setInterestRate(new BigDecimal("5.0000"));
        request.setInterestBasis(InterestBasis.ACTUAL_365);
        request.setPlacementDate(LocalDate.of(2026, 1, 1));
        request.setMaturityDate(LocalDate.of(2026, 2, 1));
        return request;
    }

    private User maker() {
        return User.builder().userId(1L).email("maker@liquidityhub.com").name("Maker").build();
    }

    @Test
    void createPlacementComputesInterestAndSetsPendingStatus() {
        CreatePlacementRequest request = validCreateRequest();
        when(entityRepository.findById(1L)).thenReturn(Optional.of(CorporateEntity.builder().entityId(1L).build()));
        when(accountRepository.findById(2L)).thenReturn(Optional.of(BankAccount.builder().accountId(2L).build()));
        when(placementMapper.toResponse(any())).thenReturn(PlacementResponse.builder().placementId(10L).build());
        when(placementRepository.save(any(Placement.class))).thenAnswer(invocation -> {
            Placement placement = invocation.getArgument(0);
            placement.setPlacementId(10L);
            return placement;
        });

        try (MockedStatic<SecurityUtil> security = mockStatic(SecurityUtil.class)) {
            security.when(SecurityUtil::getCurrentUserId).thenReturn(1L);
            security.when(SecurityUtil::getCurrentUserEmail).thenReturn("maker@liquidityhub.com");
            security.when(SecurityUtil::getClientIp).thenReturn("127.0.0.1");
            when(userRepository.findById(1L)).thenReturn(Optional.of(maker()));

            placementService.createPlacement(request);
        }

        ArgumentCaptor<Placement> captor = ArgumentCaptor.forClass(Placement.class);
        verify(placementRepository).save(captor.capture());
        Placement saved = captor.getValue();
        assertEquals(PlacementStatus.PENDING_APPROVAL, saved.getStatus());
        assertEquals(0, saved.getExpectedInterest().compareTo(new BigDecimal("4246.5753")));
    }

    @Test
    void createPlacementRejectsMaturityNotAfterPlacement() {
        CreatePlacementRequest request = validCreateRequest();
        request.setMaturityDate(request.getPlacementDate());

        assertThrows(BusinessRuleViolationException.class,
                () -> placementService.createPlacement(request));
        verify(placementRepository, never()).save(any());
    }

    @Test
    void approveRejectsSelfApprovalViaMakerChecker() {
        Placement placement = Placement.builder()
                .placementId(5L)
                .status(PlacementStatus.PENDING_APPROVAL)
                .makerUser(maker())
                .build();
        when(placementRepository.findById(5L)).thenReturn(Optional.of(placement));

        try (MockedStatic<SecurityUtil> security = mockStatic(SecurityUtil.class)) {
            security.when(SecurityUtil::getCurrentUserId).thenReturn(1L);
            when(userRepository.findById(1L)).thenReturn(Optional.of(maker()));

            assertThrows(MakerCheckerViolationException.class,
                    () -> placementService.approvePlacement(5L));
        }
    }

    @Test
    void approveRejectsNonPendingPlacement() {
        Placement placement = Placement.builder()
                .placementId(5L)
                .status(PlacementStatus.ACTIVE)
                .makerUser(maker())
                .build();
        when(placementRepository.findById(5L)).thenReturn(Optional.of(placement));

        assertThrows(InvalidStatusTransitionException.class,
                () -> placementService.approvePlacement(5L));
    }

    @Test
    void withdrawRejectsNonActivePlacement() {
        Placement placement = Placement.builder()
                .placementId(5L)
                .status(PlacementStatus.PENDING_APPROVAL)
                .makerUser(maker())
                .build();
        when(placementRepository.findById(5L)).thenReturn(Optional.of(placement));

        assertThrows(InvalidStatusTransitionException.class,
                () -> placementService.withdrawPlacement(5L));
    }
}
