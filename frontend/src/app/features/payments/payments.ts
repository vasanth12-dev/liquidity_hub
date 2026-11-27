import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, PaymentResponse } from '../../core/models';

@Component({
  selector: 'app-payments',
  imports: [CommonModule, FormsModule],
  templateUrl: './payments.html',
})
export class Payments implements OnInit {
  page?: Page<PaymentResponse>;
  pageIndex = 0;
  pendingMode = false;
  loading = false;
  error = '';
  success = '';

  readonly paymentMethods = ['WIRE', 'ACH', 'SEPA', 'INTERNAL', 'BOOK_TRANSFER'];

  form = {
    initiatingEntityId: null as number | null,
    payingAccountId: null as number | null,
    payingEntityId: null as number | null,
    beneficiaryName: '',
    beneficiaryAccountRef: '',
    amount: null as number | null,
    currency: '',
    paymentDate: new Date().toISOString().substring(0, 10),
    purpose: '',
    paymentMethod: 'WIRE',
  };

  rejectingId: number | null = null;
  rejectReason = '';

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    const source = this.pendingMode
      ? this.api.pendingPayments(this.pageIndex)
      : this.api.listPayments(this.pageIndex);
    source.subscribe({
      next: (p) => { this.page = p; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load payments'; this.loading = false; },
    });
  }

  showAll(): void {
    this.pendingMode = false;
    this.pageIndex = 0;
    this.load();
  }

  showPending(): void {
    this.pendingMode = true;
    this.pageIndex = 0;
    this.load();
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
    return this.auth.hasAnyRole('CASH_OPS', 'TREASURY_ANALYST', 'TREASURY_ADMIN');
  }

  create(): void {
    this.error = '';
    this.success = '';
    this.api.createPayment({
      initiatingEntityId: this.form.initiatingEntityId,
      payingAccountId: this.form.payingAccountId,
      payingEntityId: this.form.payingEntityId,
      beneficiaryName: this.form.beneficiaryName,
      beneficiaryAccountRef: this.form.beneficiaryAccountRef,
      amount: this.form.amount,
      currency: this.form.currency,
      paymentDate: this.form.paymentDate,
      purpose: this.form.purpose,
      paymentMethod: this.form.paymentMethod,
    }).subscribe({
      next: () => {
        this.success = 'Payment instruction created.';
        this.form.beneficiaryName = '';
        this.form.beneficiaryAccountRef = '';
        this.form.amount = null;
        this.form.purpose = '';
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create payment'; },
    });
  }

  authorise(id: number): void {
    this.run(this.api.authorisePayment(id), 'Payment authorised.');
  }

  execute(id: number): void {
    this.run(this.api.executePayment(id), 'Payment executed.');
  }

  cancel(id: number): void {
    this.run(this.api.cancelPayment(id), 'Payment cancelled.');
  }

  startReject(id: number): void {
    this.rejectingId = id;
    this.rejectReason = '';
  }

  cancelReject(): void {
    this.rejectingId = null;
    this.rejectReason = '';
  }

  confirmReject(id: number): void {
    this.error = '';
    this.success = '';
    this.api.rejectPayment(id, this.rejectReason).subscribe({
      next: () => {
        this.success = 'Payment rejected.';
        this.rejectingId = null;
        this.rejectReason = '';
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to reject payment'; },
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

  isManager(): boolean {
    return this.auth.hasAnyRole('TREASURY_MANAGER', 'TREASURY_ADMIN');
  }

  isCashOps(): boolean {
    return this.auth.hasAnyRole('CASH_OPS', 'TREASURY_ADMIN');
  }

  badgeClass(status: string): string {
    switch (status) {
      case 'EXECUTED': return 'bg-success';
      case 'AUTHORISED': return 'bg-info';
      case 'PENDING': return 'bg-warning text-dark';
      case 'REJECTED': return 'bg-danger';
      case 'CANCELLED': return 'bg-secondary';
      default: return 'bg-light text-dark';
    }
  }
}
