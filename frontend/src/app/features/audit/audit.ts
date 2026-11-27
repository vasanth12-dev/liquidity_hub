import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, AuditResponse } from '../../core/models';

@Component({
  selector: 'app-audit',
  imports: [CommonModule, FormsModule],
  templateUrl: './audit.html',
})
export class Audit implements OnInit {
  data?: Page<AuditResponse>;
  page = 0;
  loading = false;
  error = '';

  filterEntityType = '';
  filterRecordId?: number;
  filtered = false;

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listAudit(this.page).subscribe({
      next: (d) => { this.data = d; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load audit log'; this.loading = false; },
    });
  }

  search(): void {
    if (!this.filterEntityType || this.filterRecordId === undefined || this.filterRecordId === null) {
      this.error = 'Entity type and record id are required';
      return;
    }
    this.loading = true;
    this.error = '';
    this.filtered = true;
    this.page = 0;
    this.api.auditForEntity(this.filterEntityType, this.filterRecordId, this.page).subscribe({
      next: (d) => { this.data = d; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load audit log'; this.loading = false; },
    });
  }

  clear(): void {
    this.filterEntityType = '';
    this.filterRecordId = undefined;
    this.filtered = false;
    this.page = 0;
    this.load();
  }

  prev(): void {
    if (this.data && !this.data.first) { this.page--; this.reload(); }
  }

  next(): void {
    if (this.data && !this.data.last) { this.page++; this.reload(); }
  }

  private reload(): void {
    if (this.filtered && this.filterEntityType && this.filterRecordId !== undefined) {
      this.loading = true;
      this.error = '';
      this.api.auditForEntity(this.filterEntityType, this.filterRecordId, this.page).subscribe({
        next: (d) => { this.data = d; this.loading = false; },
        error: (e) => { this.error = e?.error?.message ?? 'Failed to load audit log'; this.loading = false; },
      });
    } else {
      this.load();
    }
  }

  outcomeClass(outcome: string): string {
    switch (outcome) {
      case 'SUCCESS': return 'bg-success';
      case 'FAILURE':
      case 'DENIED': return 'bg-danger';
      default: return 'bg-secondary';
    }
  }
}
