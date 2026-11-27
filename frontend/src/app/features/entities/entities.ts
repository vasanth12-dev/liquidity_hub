import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { EntityResponse, Page } from '../../core/models';

@Component({
  selector: 'app-entities',
  imports: [CommonModule, FormsModule],
  templateUrl: './entities.html',
})
export class Entities implements OnInit {
  page?: Page<EntityResponse>;
  items: EntityResponse[] = [];
  loading = false;
  error = '';
  success = '';

  form: {
    entityName: string;
    registrationNumber: string;
    country: string;
    currency: string;
    parentEntityId: number | null;
    treasuryRegionId: string;
  } = {
    entityName: '',
    registrationNumber: '',
    country: '',
    currency: '',
    parentEntityId: null,
    treasuryRegionId: '',
  };

  statusOptions = ['ACTIVE', 'DORMANT', 'LIQUIDATING'];
  statusSelection: Record<number, string> = {};

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(page = 0): void {
    this.loading = true;
    this.error = '';
    this.api.listEntities(page).subscribe({
      next: (p) => {
        this.page = p;
        this.items = p.content;
        this.loading = false;
      },
      error: (e) => {
        this.error = e?.error?.message ?? 'Failed to load entities';
        this.loading = false;
      },
    });
  }

  save(): void {
    this.error = '';
    this.success = '';
    this.api.createEntity({
      entityName: this.form.entityName,
      registrationNumber: this.form.registrationNumber,
      country: this.form.country,
      currency: this.form.currency,
      parentEntityId: this.form.parentEntityId,
      treasuryRegionId: this.form.treasuryRegionId,
    }).subscribe({
      next: () => {
        this.success = 'Entity created';
        this.form = {
          entityName: '',
          registrationNumber: '',
          country: '',
          currency: '',
          parentEntityId: null,
          treasuryRegionId: '',
        };
        this.load(this.page?.number ?? 0);
      },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to create entity'; },
    });
  }

  changeStatus(e: EntityResponse): void {
    const status = this.statusSelection[e.entityId];
    if (!status) {
      return;
    }
    this.error = '';
    this.success = '';
    this.api.updateEntityStatus(e.entityId, status).subscribe({
      next: () => {
        this.success = `Status updated for ${e.entityName}`;
        this.load(this.page?.number ?? 0);
      },
      error: (err) => { this.error = err?.error?.message ?? 'Failed to update status'; },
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
