package com.liquidityhub.scheduler;

import com.liquidityhub.constants.AppConstants;
import com.liquidityhub.entity.IntercompanyInterest;
import com.liquidityhub.entity.IntercompanyLoan;
import com.liquidityhub.entity.Placement;
import com.liquidityhub.entity.PoolStructure;
import com.liquidityhub.entity.enums.InterestStatus;
import com.liquidityhub.entity.enums.LoanStatus;
import com.liquidityhub.entity.enums.NotificationCategory;
import com.liquidityhub.entity.enums.NotificationPriority;
import com.liquidityhub.entity.enums.PlacementStatus;
import com.liquidityhub.entity.enums.PoolStatus;
import com.liquidityhub.entity.enums.PoolType;
import com.liquidityhub.entity.enums.SweepFrequency;
import com.liquidityhub.repository.IntercompanyInterestRepository;
import com.liquidityhub.repository.IntercompanyLoanRepository;
import com.liquidityhub.repository.PlacementRepository;
import com.liquidityhub.repository.PoolStructureRepository;
import com.liquidityhub.service.NotificationPublisher;
import com.liquidityhub.service.SweepService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Automated treasury background jobs: placement maturity processing, monthly
 * intercompany interest accrual, overdue-interest flagging and end-of-day pool
 * sweeps. Each job is fully self-contained and isolates its own failures so it
 * can never affect the others or interrupt the application.
 *
 * <p>Schedules use server-local cron expressions. They can be tuned (or pointed
 * at properties) without code changes to the business logic.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TreasuryScheduler {

    private static final int MATURITY_REMINDER_DAYS = 7;

    private final PlacementRepository placementRepository;
    private final IntercompanyLoanRepository loanRepository;
    private final IntercompanyInterestRepository interestRepository;
    private final PoolStructureRepository poolRepository;
    private final SweepService sweepService;
    private final NotificationPublisher notificationPublisher;

    /**
     * Daily at 18:00 — mark matured placements and send maturity reminders.
     */
    @Scheduled(cron = "0 0 18 * * *")
    @Transactional
    public void processPlacementMaturities() {
        try {
            LocalDate today = LocalDate.now();
            List<Placement> active = placementRepository.findByStatus(PlacementStatus.ACTIVE);
            int matured = 0;
            int reminders = 0;
            for (Placement placement : active) {
                long daysToMaturity = ChronoUnit.DAYS.between(today, placement.getMaturityDate());
                if (daysToMaturity <= 0) {
                    placement.setStatus(PlacementStatus.MATURED);
                    placementRepository.save(placement);
                    matured++;
                    notificationPublisher.notifyUser(placement.getMakerUser().getUserId(),
                            "Placement matured",
                            "Placement #" + placement.getPlacementId() + " (" + placement.getPrincipal()
                                    + " " + placement.getCurrency() + ") has matured. Expected interest "
                                    + placement.getExpectedInterest() + ".",
                            NotificationCategory.PLACEMENT, NotificationPriority.HIGH);
                } else if (daysToMaturity == MATURITY_REMINDER_DAYS) {
                    reminders++;
                    notificationPublisher.notifyUser(placement.getMakerUser().getUserId(),
                            "Placement maturing soon",
                            "Placement #" + placement.getPlacementId() + " matures on "
                                    + placement.getMaturityDate() + ".",
                            NotificationCategory.PLACEMENT, NotificationPriority.MEDIUM);
                }
            }
            log.info("Placement maturity job complete: {} matured, {} reminders sent", matured, reminders);
        } catch (Exception ex) {
            log.error("Placement maturity job failed", ex);
        }
    }

    /**
     * Monthly on the 1st at 01:00 — accrue the previous month's interest for all
     * active / partially repaid intercompany loans (idempotent per period).
     */
    @Scheduled(cron = "0 0 1 1 * *")
    @Transactional
    public void accrueMonthlyInterest() {
        try {
            YearMonth period = YearMonth.now().minusMonths(1);
            String periodLabel = period.toString();
            int daysInMonth = period.lengthOfMonth();
            BigDecimal divisor = BigDecimal.valueOf(100L * AppConstants.DAYS_IN_YEAR_365);

            List<IntercompanyLoan> loans = loanRepository.findByStatusIn(
                    List.of(LoanStatus.ACTIVE, LoanStatus.PARTIALLY_REPAID));
            int created = 0;
            for (IntercompanyLoan loan : loans) {
                if (interestRepository.existsByLoan_LoanIdAndAccrualPeriod(loan.getLoanId(), periodLabel)) {
                    continue;
                }
                BigDecimal amount = loan.getOutstandingBalance()
                        .multiply(loan.getInterestRate())
                        .multiply(BigDecimal.valueOf(daysInMonth))
                        .divide(divisor, AppConstants.MONETARY_SCALE, RoundingMode.HALF_UP);
                interestRepository.save(IntercompanyInterest.builder()
                        .loan(loan)
                        .accrualPeriod(periodLabel)
                        .accruedAmount(amount)
                        .settledAmount(BigDecimal.ZERO)
                        .status(InterestStatus.ACCRUED)
                        .build());
                created++;
                notificationPublisher.notifyUser(loan.getMakerUser().getUserId(),
                        "Interest accrued",
                        "Interest of " + amount + " " + loan.getCurrency() + " accrued on loan "
                                + loan.getLoanReference() + " for " + periodLabel + ".",
                        NotificationCategory.IC_LOAN, NotificationPriority.MEDIUM);
            }
            log.info("Monthly interest accrual job complete: {} accruals created for {}", created, periodLabel);
        } catch (Exception ex) {
            log.error("Monthly interest accrual job failed", ex);
        }
    }

    /**
     * Daily at 02:00 — flag unsettled interest from past periods as OVERDUE.
     */
    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public void flagOverdueInterest() {
        try {
            String currentPeriod = YearMonth.now().toString();
            List<IntercompanyInterest> accruals = interestRepository.findByStatus(InterestStatus.ACCRUED);
            int flagged = 0;
            for (IntercompanyInterest accrual : accruals) {
                boolean pastPeriod = accrual.getAccrualPeriod().compareTo(currentPeriod) < 0;
                boolean unsettled = accrual.getSettledAmount().compareTo(accrual.getAccruedAmount()) < 0;
                if (pastPeriod && unsettled) {
                    accrual.setStatus(InterestStatus.OVERDUE);
                    interestRepository.save(accrual);
                    flagged++;
                    notificationPublisher.notifyUser(accrual.getLoan().getMakerUser().getUserId(),
                            "Interest overdue",
                            "Interest for loan " + accrual.getLoan().getLoanReference() + " period "
                                    + accrual.getAccrualPeriod() + " is overdue.",
                            NotificationCategory.IC_LOAN, NotificationPriority.HIGH);
                }
            }
            log.info("Overdue interest job complete: {} accruals flagged overdue", flagged);
        } catch (Exception ex) {
            log.error("Overdue interest job failed", ex);
        }
    }

    /**
     * Daily at 18:30 — execute end-of-day sweeps for active pools configured with
     * EOD frequency. Notional pools are skipped (no physical movement). Each pool
     * is swept independently so one failure does not stop the rest.
     */
    @Scheduled(cron = "0 30 18 * * *")
    public void runEndOfDaySweeps() {
        int swept = 0;
        for (PoolStructure pool : poolRepository.findAll()) {
            if (pool.getStatus() != PoolStatus.ACTIVE
                    || pool.getSweepFrequency() != SweepFrequency.EOD
                    || pool.getPoolType() == PoolType.NOTIONAL) {
                continue;
            }
            try {
                sweepService.executeSweep(pool.getPoolId());
                swept++;
            } catch (Exception ex) {
                log.error("EOD sweep failed for pool {}", pool.getPoolId(), ex);
            }
        }
        log.info("End-of-day sweep job complete: {} pool(s) swept", swept);
    }
}
