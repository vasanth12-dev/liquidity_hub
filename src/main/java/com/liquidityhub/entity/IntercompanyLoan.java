package com.liquidityhub.entity;

import com.liquidityhub.entity.enums.LoanStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * An intercompany loan between two distinct group entities, subject to the
 * maker-checker control. Outstanding balance and total repaid are maintained
 * server-side.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "intercompany_loans")
public class IntercompanyLoan extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "loan_id")
    private Long loanId;

    @Column(name = "loan_reference", nullable = false, unique = true, length = 50)
    private String loanReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lender_entity_id", nullable = false)
    private CorporateEntity lenderEntity;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lender_account_id", nullable = false)
    private BankAccount lenderAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "borrower_entity_id", nullable = false)
    private CorporateEntity borrowerEntity;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "borrower_account_id", nullable = false)
    private BankAccount borrowerAccount;

    @Column(name = "loan_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal loanAmount;

    @Column(name = "currency", nullable = false, length = 5)
    private String currency;

    @Column(name = "interest_rate", nullable = false, precision = 7, scale = 4)
    private BigDecimal interestRate;

    @Column(name = "value_date", nullable = false)
    private LocalDate valueDate;

    @Column(name = "maturity_date", nullable = false)
    private LocalDate maturityDate;

    @Column(name = "outstanding_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal outstandingBalance;

    @Column(name = "total_repaid", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalRepaid;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "maker_user_id", nullable = false)
    private User makerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "checker_user_id")
    private User checkerUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private LoanStatus status;
}
