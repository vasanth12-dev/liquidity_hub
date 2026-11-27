import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, UserResponse } from '../../core/models';

@Component({
  selector: 'app-users',
  imports: [CommonModule, FormsModule],
  templateUrl: './users.html',
})
export class Users implements OnInit {
  data?: Page<UserResponse>;
  page = 0;
  loading = false;
  error = '';
  success = '';

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listUsers(this.page).subscribe({
      next: (d) => { this.data = d; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load users'; this.loading = false; },
    });
  }

  prev(): void {
    if (this.data && !this.data.first) { this.page--; this.load(); }
  }

  next(): void {
    if (this.data && !this.data.last) { this.page++; this.load(); }
  }

  activate(id: number): void {
    this.error = '';
    this.success = '';
    this.api.activateUser(id).subscribe({
      next: () => { this.success = 'User activated'; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to activate user'; },
    });
  }

  deactivate(id: number): void {
    this.error = '';
    this.success = '';
    this.api.deactivateUser(id).subscribe({
      next: () => { this.success = 'User deactivated'; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to deactivate user'; },
    });
  }

  lock(id: number): void {
    this.error = '';
    this.success = '';
    this.api.lockUser(id).subscribe({
      next: () => { this.success = 'User locked'; this.load(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to lock user'; },
    });
  }

  roleClass(role: string): string {
    return role === 'TREASURY_ADMIN' ? 'bg-dark' : 'bg-info text-dark';
  }

  statusClass(status: string): string {
    switch (status) {
      case 'ACTIVE': return 'bg-success';
      case 'INACTIVE': return 'bg-secondary';
      case 'LOCKED': return 'bg-danger';
      default: return 'bg-secondary';
    }
  }
}
