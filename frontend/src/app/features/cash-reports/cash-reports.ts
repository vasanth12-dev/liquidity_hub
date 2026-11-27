import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, CashReportResponse } from '../../core/models';

@Component({
  selector: 'app-cash-reports',
  imports: [CommonModule, FormsModule],
  templateUrl: './cash-reports.html',
})
export class CashReports implements OnInit {
  page?: Page<CashReportResponse>;
  pageIndex = 0;
  loading = false;
  error = '';
  success = '';

  form = {
    reportDate: new Date().toISOString().substring(0, 10),
    scopeType: 'ALL',
    entityScope: '',
  };

  scopeTypes = ['ALL', 'ENTITY', 'REGION', 'CURRENCY'];

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listCashReports(this.pageIndex).subscribe({
      next: (p) => { this.page = p; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load cash reports'; this.loading = false; },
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
    this.api.generateCashReport({
      reportDate: this.form.reportDate,
      scopeType: this.form.scopeType,
      entityScope: this.form.entityScope,
    }).subscribe({
      next: () => {
        this.success = 'Cash report generated.';
        this.form = {
          reportDate: new Date().toISOString().substring(0, 10),
          scopeType: 'ALL',
          entityScope: '',
        };
        this.pageIndex = 0;
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to generate cash report'; },
    });
  }

  finalise(r: CashReportResponse): void {
    this.error = '';
    this.success = '';
    this.api.finaliseCashReport(r.reportId).subscribe({
      next: () => { this.success = 'Cash report finalised.'; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to finalise cash report'; },
    });
  }
}
