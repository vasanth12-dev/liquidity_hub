import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, PositionResponse, PositionSummaryResponse } from '../../core/models';

@Component({
  selector: 'app-positions',
  imports: [CommonModule, FormsModule],
  templateUrl: './positions.html',
})
export class Positions implements OnInit {
  page?: Page<PositionResponse>;
  pageIndex = 0;
  loading = false;
  error = '';
  success = '';

  form = {
    accountId: undefined as number | undefined,
    positionDate: new Date().toISOString().substring(0, 10),
    openingBalance: 0,
    totalCredits: 0,
    totalDebits: 0,
  };

  summaryDate = new Date().toISOString().substring(0, 10);
  summaryEntityId?: number;
  summary?: PositionSummaryResponse;

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listPositions(this.pageIndex).subscribe({
      next: (p) => { this.page = p; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load positions'; this.loading = false; },
    });
  }

  prev(): void {
    if (this.page && !this.page.first) { this.pageIndex--; this.load(); }
  }

  next(): void {
    if (this.page && !this.page.last) { this.pageIndex++; this.load(); }
  }

  save(): void {
    this.error = '';
    this.success = '';
    this.api.createPosition({
      accountId: this.form.accountId,
      positionDate: this.form.positionDate,
      openingBalance: this.form.openingBalance,
      totalCredits: this.form.totalCredits,
      totalDebits: this.form.totalDebits,
    }).subscribe({
      next: () => {
        this.success = 'Position created.';
        this.form = {
          accountId: undefined,
          positionDate: new Date().toISOString().substring(0, 10),
          openingBalance: 0,
          totalCredits: 0,
          totalDebits: 0,
        };
        this.pageIndex = 0;
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create position'; },
    });
  }

  confirm(p: PositionResponse): void {
    this.error = '';
    this.success = '';
    this.api.confirmPosition(p.positionId).subscribe({
      next: () => { this.success = 'Position confirmed.'; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to confirm position'; },
    });
  }

  loadSummary(): void {
    this.error = '';
    this.api.positionSummary(this.summaryDate, this.summaryEntityId).subscribe({
      next: (s) => { this.summary = s; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load summary'; },
    });
  }

  currencies(map: Record<string, number> | undefined): string[] {
    return map ? Object.keys(map) : [];
  }
}
