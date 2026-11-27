import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { AccountResponse, SignatoryResponse, Page } from '../../core/models';

@Component({
  selector: 'app-accounts',
  imports: [CommonModule, FormsModule],
  templateUrl: './accounts.html',
})
export class Accounts implements OnInit {
  page?: Page<AccountResponse>;
  items: AccountResponse[] = [];
  loading = false;
  error = '';
  success = '';

  accountTypes = ['CURRENT', 'OVERDRAFT', 'POOL_HEADER', 'POOL_MEMBER', 'ESCROW'];

  form: {
    entityId: number | null;
    bankName: string;
    branchName: string;
    accountNumber: string;
    iban: string;
    currency: string;
    accountType: string;
    purpose: string;
  } = {
    entityId: null,
    bankName: '',
    branchName: '',
    accountNumber: '',
    iban: '',
    currency: '',
    accountType: 'CURRENT',
    purpose: '',
  };

  // Signatories panel
  selectedAccountId?: number;
  signatoryList: SignatoryResponse[] = [];
  signatoryError = '';
  authLevels = ['SINGLE', 'JOINT_A', 'JOINT_B'];
  sigForm: {
    userId: number | null;
    authorisationLevel: string;
    effectiveDate: string;
  } = {
    userId: null,
    authorisationLevel: 'SINGLE',
    effectiveDate: '',
  };

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(page = 0): void {
    this.loading = true;
    this.error = '';
    this.api.listAccounts(page).subscribe({
      next: (p) => {
        this.page = p;
        this.items = p.content;
        this.loading = false;
      },
      error: (e) => {
        this.error = e?.error?.message ?? 'Failed to load accounts';
        this.loading = false;
      },
    });
  }

  save(): void {
    this.error = '';
    this.success = '';
    this.api.createAccount({
      entityId: this.form.entityId,
      bankName: this.form.bankName,
      branchName: this.form.branchName,
      accountNumber: this.form.accountNumber,
      iban: this.form.iban,
      currency: this.form.currency,
      accountType: this.form.accountType,
      purpose: this.form.purpose,
    }).subscribe({
      next: () => {
        this.success = 'Account created';
        this.form = {
          entityId: null,
          bankName: '',
          branchName: '',
          accountNumber: '',
          iban: '',
          currency: '',
          accountType: 'CURRENT',
          purpose: '',
        };
        this.load(this.page?.number ?? 0);
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create account'; },
    });
  }

  freeze(a: AccountResponse): void {
    this.error = '';
    this.success = '';
    this.api.freezeAccount(a.accountId).subscribe({
      next: () => {
        this.success = `Account ${a.accountNumber} frozen`;
        this.load(this.page?.number ?? 0);
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to freeze account'; },
    });
  }

  close(a: AccountResponse): void {
    this.error = '';
    this.success = '';
    this.api.closeAccount(a.accountId).subscribe({
      next: () => {
        this.success = `Account ${a.accountNumber} closed`;
        this.load(this.page?.number ?? 0);
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to close account'; },
    });
  }

  showSignatories(a: AccountResponse): void {
    this.selectedAccountId = a.accountId;
    this.loadSignatories();
  }

  loadSignatories(): void {
    if (this.selectedAccountId === undefined) {
      return;
    }
    this.signatoryError = '';
    this.api.signatories(this.selectedAccountId).subscribe({
      next: (s) => { this.signatoryList = s; },
      error: (e) => { this.signatoryError = e?.error?.message ?? 'Failed to load signatories'; },
    });
  }

  addSignatory(): void {
    if (this.selectedAccountId === undefined) {
      return;
    }
    this.signatoryError = '';
    this.api.addSignatory(this.selectedAccountId, {
      userId: this.sigForm.userId,
      authorisationLevel: this.sigForm.authorisationLevel,
      effectiveDate: this.sigForm.effectiveDate,
    }).subscribe({
      next: () => {
        this.sigForm = { userId: null, authorisationLevel: 'SINGLE', effectiveDate: '' };
        this.loadSignatories();
      },
      error: (e) => { this.signatoryError = e?.error?.message ?? 'Failed to add signatory'; },
    });
  }

  revokeSignatory(s: SignatoryResponse): void {
    this.signatoryError = '';
    this.api.revokeSignatory(s.signatoryId).subscribe({
      next: () => { this.loadSignatories(); },
      error: (e) => { this.signatoryError = e?.error?.message ?? 'Failed to revoke signatory'; },
    });
  }

  prev(): void {
    if (this.page && !this.page.first) {
      this.load(this.page.number - 1);
    }
  }

  next(): void {
    if (this.page && !this.page.last) {
      this.load(this.page.number + 1);
    }
  }
}
