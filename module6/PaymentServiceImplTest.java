package com.liquidityhub.service;

import com.liquidityhub.audit.AuditService;
import com.liquidityhub.entity.PaymentInstruction;
import com.liquidityhub.entity.User;
import com.liquidityhub.entity.enums.PaymentStatus;
import com.liquidityhub.entity.enums.UserRole;
import com.liquidityhub.exception.InvalidStatusTransitionException;
import com.liquidityhub.exception.UnauthorizedOperationException;
import com.liquidityhub.mapper.PaymentMapper;
import com.liquidityhub.repository.BankAccountRepository;
import com.liquidityhub.repository.CorporateEntityRepository;
import com.liquidityhub.repository.DailyPositionRepository;
import com.liquidityhub.repository.PaymentInstructionRepository;
import com.liquidityhub.repository.UserRepository;
import com.liquidityhub.service.impl.PaymentServiceImpl;
import com.liquidityhub.util.SecurityUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    @Mock
    private PaymentInstructionRepository paymentRepository;
    @Mock
    private CorporateEntityRepository entityRepository;
    @Mock
    private BankAccountRepository accountRepository;
    @Mock
    private DailyPositionRepository positionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private PaymentMapper paymentMapper;
    @Mock
    private AuditService auditService;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    @Test
    void authoriseRejectsNonPendingPayment() {
        PaymentInstruction payment = PaymentInstruction.builder()
                .instructionId(1L)
                .status(PaymentStatus.EXECUTED)
                .makerUser(User.builder().userId(2L).build())
                .build();
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));

        assertThrows(InvalidStatusTransitionException.class,
                () -> paymentService.authorisePayment(1L));
    }

    @Test
    void cancelPendingByNonMakerIsRejected() {
        PaymentInstruction payment = PaymentInstruction.builder()
                .instructionId(1L)
                .status(PaymentStatus.PENDING)
                .makerUser(User.builder().userId(2L).build())
                .build();
        when(paymentRepository.findById(1L)).thenReturn(Optional.of(payment));

        try (MockedStatic<SecurityUtil> security = mockStatic(SecurityUtil.class)) {
            security.when(SecurityUtil::getCurrentUserId).thenReturn(3L);
            when(userRepository.findById(3L)).thenReturn(Optional.of(
                    User.builder().userId(3L).role(UserRole.CASH_OPS).build()));

            assertThrows(UnauthorizedOperationException.class,
                    () -> paymentService.cancelPayment(1L));
        }
    }
}
