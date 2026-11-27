import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, TreasuryReportResponse } from '../../core/models';

@Component({
  selector: 'app-treasury-reports',
  imports: [CommonModule, FormsModule],
  templateUrl: './treasury-reports.html',
})
export class TreasuryReports implements OnInit {
  readonly reportTypes = [
    'DAILY_POSITION', 'LIQUIDITY_SUMMARY', 'PLACEMENT_LADDER', 'IC_LOAN_BOOK',
    'PAYMENT_VOLUME', 'FX_EXPOSURE', 'POOL_UTILISATION', 'IDLE_CASH',
  ];
  readonly scopeTypes = ['ALL', 'ENTITY', 'REGION', 'CURRENCY'];

  page?: Page<TreasuryReportResponse>;
  pageIndex = 0;
  loading = false;
  error = '';

  // Generate form
  form = {
    reportType: 'DAILY_POSITION',
    scopeType: 'ALL',
    entityScope: '',
    periodFrom: new Date().toISOString().substring(0, 10),
    periodTo: new Date().toISOString().substring(0, 10),
  };
  generating = false;
  generateError = '';

  // View metrics
  selectedReport?: TreasuryReportResponse;
  metricsPretty = '';
  metricsError = '';

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listTreasuryReports(this.pageIndex).subscribe({
      next: (p) => { this.page = p; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load treasury reports'; this.loading = false; },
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

  generate(): void {
    this.generating = true;
    this.generateError = '';
    this.api.generateTreasuryReport({
      reportType: this.form.reportType,
      scopeType: this.form.scopeType,
      entityScope: this.form.entityScope,
      periodFrom: this.form.periodFrom,
      periodTo: this.form.periodTo,
    }).subscribe({
      next: () => { this.generating = false; this.pageIndex = 0; this.load(); },
      error: (e) => { this.generateError = e?.error?.message ?? 'Failed to generate report'; this.generating = false; },
    });
  }

  viewMetrics(id: number): void {
    this.metricsError = '';
    this.metricsPretty = '';
    this.selectedReport = undefined;
    this.api.getTreasuryReport(id).subscribe({
      next: (r) => {
        this.selectedReport = r;
        try {
          this.metricsPretty = JSON.stringify(JSON.parse(r.metrics), null, 2);
        } catch {
          this.metricsPretty = r.metrics ?? '';
        }
      },
      error: (e) => { this.metricsError = e?.error?.message ?? 'Failed to load metrics'; },
    });
  }
}
