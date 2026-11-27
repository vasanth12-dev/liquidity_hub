import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, PoolResponse, PoolDetailResponse, SweepResponse } from '../../core/models';

@Component({
  selector: 'app-pools',
  imports: [CommonModule, FormsModule],
  templateUrl: './pools.html',
})
export class Pools implements OnInit {
  pools?: Page<PoolResponse>;
  page = 0;
  loading = false;
  error = '';
  success = '';

  createForm = { poolName: '', poolType: 'NOTIONAL', headerAccountId: 0, currency: '', sweepFrequency: 'EOD' };
  readonly poolTypes = ['NOTIONAL', 'ZERO_BALANCING', 'TARGET_BALANCING'];
  readonly sweepFrequencies = ['EOD', 'INTRADAY', 'MANUAL'];
  readonly sweepDirections = ['AUTO_SWEEP', 'AUTO_TOP_UP', 'BOTH'];

  detail?: PoolDetailResponse;
  detailLoading = false;
  memberForm = { memberAccountId: 0, targetBalance: 0, minimumBalance: 0, sweepDirection: 'AUTO_SWEEP' };

  lastSweep?: SweepResponse;
  sweeps?: Page<SweepResponse>;
  sweepPage = 0;

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listPools(this.page).subscribe({
      next: (p) => { this.pools = p; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load pools'; this.loading = false; },
    });
  }

  prev(): void {
    if (this.pools && !this.pools.first) { this.page--; this.load(); }
  }

  next(): void {
    if (this.pools && !this.pools.last) { this.page++; this.load(); }
  }

  createPool(): void {
    this.error = '';
    this.success = '';
    this.api.createPool(this.createForm).subscribe({
      next: () => {
        this.success = 'Pool created';
        this.createForm = { poolName: '', poolType: 'NOTIONAL', headerAccountId: 0, currency: '', sweepFrequency: 'EOD' };
        this.load();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create pool'; },
    });
  }

  manage(id: number): void {
    this.detailLoading = true;
    this.error = '';
    this.lastSweep = undefined;
    this.api.getPool(id).subscribe({
      next: (d) => { this.detail = d; this.detailLoading = false; this.loadSweeps(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load pool'; this.detailLoading = false; },
    });
  }

  closeDetail(): void {
    this.detail = undefined;
    this.sweeps = undefined;
    this.lastSweep = undefined;
  }

  reloadDetail(): void {
    if (this.detail) { this.manage(this.detail.poolId); }
  }

  addMember(): void {
    if (!this.detail) { return; }
    this.error = '';
    this.success = '';
    this.api.addMember(this.detail.poolId, this.memberForm).subscribe({
      next: () => {
        this.success = 'Member added';
        this.memberForm = { memberAccountId: 0, targetBalance: 0, minimumBalance: 0, sweepDirection: 'AUTO_SWEEP' };
        this.reloadDetail();
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to add member'; },
    });
  }

  removeMember(membershipId: number): void {
    if (!this.detail) { return; }
    this.error = '';
    this.success = '';
    this.api.removeMember(this.detail.poolId, membershipId).subscribe({
      next: () => { this.success = 'Member removed'; this.reloadDetail(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to remove member'; },
    });
  }

  suspend(): void {
    if (!this.detail) { return; }
    this.error = '';
    this.success = '';
    this.api.suspendPool(this.detail.poolId).subscribe({
      next: () => { this.success = 'Pool suspended'; this.reloadDetail(); this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to suspend pool'; },
    });
  }

  executeSweep(): void {
    if (!this.detail) { return; }
    this.error = '';
    this.success = '';
    this.api.executeSweep(this.detail.poolId).subscribe({
      next: (s) => { this.lastSweep = s; this.success = 'Sweep executed'; this.loadSweeps(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to execute sweep'; },
    });
  }

  loadSweeps(): void {
    if (!this.detail) { return; }
    this.api.listSweeps(this.detail.poolId, this.sweepPage).subscribe({
      next: (p) => { this.sweeps = p; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load sweeps'; },
    });
  }

  prevSweeps(): void {
    if (this.sweeps && !this.sweeps.first) { this.sweepPage--; this.loadSweeps(); }
  }

  nextSweeps(): void {
    if (this.sweeps && !this.sweeps.last) { this.sweepPage++; this.loadSweeps(); }
  }
}
