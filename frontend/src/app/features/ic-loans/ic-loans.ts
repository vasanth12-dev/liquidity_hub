import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, LoanResponse, LoanDetailResponse } from '../../core/models';

@Component({
  selector: 'app-ic-loans',
  imports: [CommonModule, FormsModule],
  templateUrl: './ic-loans.html',
})
export class IcLoans implements OnInit {
  page?: Page<LoanResponse>;
  pageIndex = 0;
  loading = false;
  error = '';
  success = '';

  detail?: LoanDetailResponse;
  detailLoanId: number | null = null;

  form = {
    lenderEntityId: null as number | null,
    lenderAccountId: null as number | null,
    borrowerEntityId: null as number | null,
    borrowerAccountId: null as number | null,
    loanAmount: null as number | null,
    currency: '',
    interestRate: null as number | null,
    valueDate: new Date().toISOString().substring(0, 10),
    maturityDate: '',
  };

  repayAmount: Record<number, number | null> = {};
  accrualPeriod: Record<number, string> = {};
  settlementAmount: Record<number, number | null> = {};

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listLoans(this.pageIndex).subscribe({
      next: (p) => { this.page = p; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load loans'; this.loading = false; },
    });
  }

  prev(): void {
    if (this.page && !this.page.first) {
      this.pageIndex--;
      this.load();
    }
  }

  next(): void {
    if (this.page && !this.page.last) {
      this.pageIndex++;
      this.load();
    }
  }

  canCreate(): boolean {
    return this.auth.hasAnyRole('IC_LOAN_OFFICER', 'TREASURY_ADMIN');
  }

  isOfficer(): boolean {
    return this.auth.hasAnyRole('IC_LOAN_OFFICER', 'TREASURY_ADMIN');
  }

  isManager(): boolean {
    return this.auth.hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN');
  }

  create(): void {
    this.error = '';
    this.success = '';
    this.api.createLoan({
      lenderEntityId: this.form.lenderEntityId,
      lenderAccountId: this.form.lenderAccountId,
      borrowerEntityId: this.form.borrowerEntityId,
      borrowerAccountId: this.form.borrowerAccountId,
      loanAmount: this.form.loanAmount,
      currency: this.form.currency,
      interestRate: this.form.interestRate,
      valueDate: this.form.valueDate,
      maturityDate: this.form.maturityDate,
    }).subscribe({
      next: () => {
        this.success = 'Loan created.';
        this.form.loanAmount = null;
        this.form.interestRate = null;
        this.form.maturityDate = '';
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create loan'; },
    });
  }

  approve(id: number): void {
    this.run(this.api.approveLoan(id), 'Loan approved.');
  }

  repay(id: number): void {
    const amount = this.repayAmount[id];
    if (amount == null) {
      this.error = 'Enter a repayment amount.';
      return;
    }
    this.error = '';
    this.success = '';
    this.api.repayLoan(id, amount).subscribe({
      next: () => {
        this.success = 'Repayment recorded.';
        this.repayAmount[id] = null;
        this.load();
        if (this.detailLoanId === id) { this.openDetail(id); }
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to repay loan'; },
    });
  }

  accrue(id: number): void {
    const period = this.accrualPeriod[id];
    if (!period) {
      this.error = 'Enter an accrual period (YYYY-MM).';
      return;
    }
    this.error = '';
    this.success = '';
    this.api.accrueInterest(id, period).subscribe({
      next: () => {
        this.success = 'Interest accrued.';
        this.accrualPeriod[id] = '';
        this.load();
        if (this.detailLoanId === id) { this.openDetail(id); }
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to accrue interest'; },
    });
  }

  openDetail(id: number): void {
    this.error = '';
    this.detailLoanId = id;
    this.api.getLoan(id).subscribe({
      next: (d) => { this.detail = d; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load loan details'; },
    });
  }

  closeDetail(): void {
    this.detail = undefined;
    this.detailLoanId = null;
  }

  settle(interestId: number): void {
    const amount = this.settlementAmount[interestId];
    if (amount == null) {
      this.error = 'Enter a settlement amount.';
      return;
    }
    this.error = '';
    this.success = '';
    this.api.settleInterest(interestId, amount).subscribe({
      next: () => {
        this.success = 'Interest settled.';
        this.settlementAmount[interestId] = null;
        if (this.detailLoanId !== null) { this.openDetail(this.detailLoanId); }
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to settle interest'; },
    });
  }

  private run(obs: { subscribe: Function }, message: string): void {
    this.error = '';
    this.success = '';
    (obs as any).subscribe({
      next: () => { this.success = message; this.load(); },
      error: (e: any) => { this.error = e?.error?.message ?? 'Action failed'; },
    });
  }

  badgeClass(status: string): string {
    switch (status) {
      case 'ACTIVE': return 'bg-success';
      case 'APPROVED': return 'bg-info';
      case 'PENDING_APPROVAL': return 'bg-warning text-dark';
      case 'SETTLED':
      case 'REPAID': return 'bg-secondary';
      case 'REJECTED': return 'bg-danger';
      default: return 'bg-light text-dark';
    }
  }
}
