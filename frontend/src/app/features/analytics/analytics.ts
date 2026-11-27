import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import {
  MaturityLadderResponse, PoolUtilResponse, IdleCashResponse,
  FXExposureResponse, PaymentVolumeResponse,
} from '../../core/models';

@Component({
  selector: 'app-analytics',
  imports: [CommonModule, FormsModule],
  templateUrl: './analytics.html',
})
export class Analytics {
  private today = new Date().toISOString().substring(0, 10);

  // Placement Ladder
  ladder?: MaturityLadderResponse;
  ladderLoading = false;
  ladderError = '';

  // Pool Utilisation
  pools: PoolUtilResponse[] = [];
  poolsLoaded = false;
  poolsLoading = false;
  poolsError = '';

  // Idle Cash
  idleDate = this.today;
  idleEntityId?: number;
  idle?: IdleCashResponse;
  idleLoading = false;
  idleError = '';

  // FX Exposure
  fxDate = this.today;
  fx?: FXExposureResponse;
  fxLoading = false;
  fxError = '';

  // Payment Volume
  pvFrom = this.today;
  pvTo = this.today;
  pv?: PaymentVolumeResponse;
  pvLoading = false;
  pvError = '';

  constructor(private api: ApiService, public auth: AuthService) {}

  keys(o?: Record<string, number>): string[] {
    return o ? Object.keys(o) : [];
  }

  runLadder(): void {
    this.ladderLoading = true;
    this.ladderError = '';
    this.api.placementLadder().subscribe({
      next: (d) => { this.ladder = d; this.ladderLoading = false; },
      error: (e) => { this.ladderError = e?.error?.message ?? 'Failed to load placement ladder'; this.ladderLoading = false; },
    });
  }

  runPools(): void {
    this.poolsLoading = true;
    this.poolsError = '';
    this.api.poolUtilisation().subscribe({
      next: (d) => { this.pools = d; this.poolsLoaded = true; this.poolsLoading = false; },
      error: (e) => { this.poolsError = e?.error?.message ?? 'Failed to load pool utilisation'; this.poolsLoading = false; },
    });
  }

  runIdle(): void {
    this.idleLoading = true;
    this.idleError = '';
    this.api.idleCash(this.idleDate, this.idleEntityId).subscribe({
      next: (d) => { this.idle = d; this.idleLoading = false; },
      error: (e) => { this.idleError = e?.error?.message ?? 'Failed to load idle cash'; this.idleLoading = false; },
    });
  }

  runFx(): void {
    this.fxLoading = true;
    this.fxError = '';
    this.api.fxExposure(this.fxDate).subscribe({
      next: (d) => { this.fx = d; this.fxLoading = false; },
      error: (e) => { this.fxError = e?.error?.message ?? 'Failed to load FX exposure'; this.fxLoading = false; },
    });
  }

  runPaymentVolume(): void {
    this.pvLoading = true;
    this.pvError = '';
    this.api.paymentVolume(this.pvFrom, this.pvTo).subscribe({
      next: (d) => { this.pv = d; this.pvLoading = false; },
      error: (e) => { this.pvError = e?.error?.message ?? 'Failed to load payment volume'; this.pvLoading = false; },
    });
  }
}
