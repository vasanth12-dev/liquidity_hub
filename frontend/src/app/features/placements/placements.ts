import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, PlacementResponse, RolloverResponse, MaturityLadderResponse } from '../../core/models';

@Component({
  selector: 'app-placements',
  imports: [CommonModule, FormsModule],
  templateUrl: './placements.html',
})
export class Placements implements OnInit {
  page?: Page<PlacementResponse>;
  pageIndex = 0;
  loading = false;
  error = '';
  success = '';

  // create form
  form = {
    entityId: 0,
    bankAccountId: 0,
    placementType: 'FIXED_DEPOSIT',
    principal: 0,
    currency: '',
    interestRate: 0,
    interestBasis: 'ACTUAL_365',
    placementDate: '',
    maturityDate: '',
  };

  placementTypes = ['FIXED_DEPOSIT', 'CALL_DEPOSIT', 'MONEY_MARKET', 'TREASURY_BILL'];
  interestBases = ['ACTUAL_365', 'ACTUAL_360', 'THIRTY_360'];

  // rollover form, keyed by placement id
  rolloverForms: Record<number, { newPrincipal: number; newInterestRate: number; newMaturityDate: string }> = {};
  approveRolloverId = 0;

  ladder?: MaturityLadderResponse;
  ladderLoading = false;

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listPlacements(this.pageIndex).subscribe({
      next: (p) => { this.page = p; this.pageIndex = p.number; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load placements'; this.loading = false; },
    });
  }

  prev(): void {
    if (this.page && !this.page.first) { this.pageIndex--; this.load(); }
  }

  next(): void {
    if (this.page && !this.page.last) { this.pageIndex++; this.load(); }
  }

  create(): void {
    this.error = '';
    this.success = '';
    this.api.createPlacement(this.form).subscribe({
      next: () => {
        this.success = 'Placement created.';
        this.form.principal = 0;
        this.form.interestRate = 0;
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create placement'; },
    });
  }

  approve(id: number): void {
    this.error = '';
    this.success = '';
    this.api.approvePlacement(id).subscribe({
      next: () => { this.success = 'Placement approved.'; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to approve placement'; },
    });
  }

  withdraw(id: number): void {
    this.error = '';
    this.success = '';
    this.api.withdrawPlacement(id).subscribe({
      next: () => { this.success = 'Placement withdrawn.'; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to withdraw placement'; },
    });
  }

  rolloverForm(id: number): { newPrincipal: number; newInterestRate: number; newMaturityDate: string } {
    if (!this.rolloverForms[id]) {
      this.rolloverForms[id] = { newPrincipal: 0, newInterestRate: 0, newMaturityDate: '' };
    }
    return this.rolloverForms[id];
  }

  rollover(id: number): void {
    this.error = '';
    this.success = '';
    this.api.createRollover(id, this.rolloverForm(id)).subscribe({
      next: (r: RolloverResponse) => {
        this.success = `Rollover created (id ${r.rolloverId}).`;
        this.approveRolloverId = r.rolloverId;
        delete this.rolloverForms[id];
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create rollover'; },
    });
  }

  approveRollover(): void {
    this.error = '';
    this.success = '';
    this.api.approveRollover(this.approveRolloverId).subscribe({
      next: () => { this.success = 'Rollover approved.'; this.approveRolloverId = 0; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to approve rollover'; },
    });
  }

  loadLadder(): void {
    this.ladderLoading = true;
    this.error = '';
    this.api.maturityLadder().subscribe({
      next: (l) => { this.ladder = l; this.ladderLoading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load maturity ladder'; this.ladderLoading = false; },
    });
  }
}
