import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { DashboardResponse } from '../../core/models';

@Component({
  selector: 'app-dashboard',
  imports: [CommonModule, FormsModule],
  templateUrl: './dashboard.html',
})
export class Dashboard implements OnInit {
  date = new Date().toISOString().substring(0, 10);
  data?: DashboardResponse;
  loading = false;
  error = '';

  constructor(private api: ApiService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.dashboard(this.date).subscribe({
      next: (d) => { this.data = d; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load dashboard'; this.loading = false; },
    });
  }

  currencies(map: Record<string, number> | undefined): string[] {
    return map ? Object.keys(map) : [];
  }
}
