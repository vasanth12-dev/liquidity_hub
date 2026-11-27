import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { Page, NotificationResponse } from '../../core/models';

@Component({
  selector: 'app-notifications',
  imports: [CommonModule, FormsModule],
  templateUrl: './notifications.html',
})
export class Notifications implements OnInit {
  data?: Page<NotificationResponse>;
  unread = 0;
  page = 0;
  loading = false;
  error = '';
  success = '';

  constructor(private api: ApiService, public auth: AuthService) {}

  ngOnInit(): void {
    this.load();
    this.refreshUnread();
  }

  load(): void {
    this.loading = true;
    this.error = '';
    this.api.listNotifications(this.page).subscribe({
      next: (d) => { this.data = d; this.loading = false; },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to load notifications'; this.loading = false; },
    });
  }

  refreshUnread(): void {
    this.api.unreadCount().subscribe({
      next: (r) => { this.unread = r.count; },
      error: () => {},
    });
  }

  prev(): void {
    if (this.data && !this.data.first) { this.page--; this.load(); }
  }

  next(): void {
    if (this.data && !this.data.last) { this.page++; this.load(); }
  }

  markRead(id: number): void {
    this.error = '';
    this.success = '';
    this.api.markRead(id).subscribe({
      next: () => { this.success = 'Notification marked read'; this.load(); this.refreshUnread(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to mark read'; },
    });
  }

  dismiss(id: number): void {
    this.error = '';
    this.success = '';
    this.api.dismiss(id).subscribe({
      next: () => { this.success = 'Notification dismissed'; this.load(); this.refreshUnread(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to dismiss'; },
    });
  }

  markAllRead(): void {
    this.error = '';
    this.success = '';
    this.api.markAllRead().subscribe({
      next: () => { this.success = 'All notifications marked read'; this.load(); this.refreshUnread(); },
      error: (e) => { this.error = e?.error?.message ?? 'Failed to mark all read'; },
    });
  }

  priorityClass(priority: string): string {
    switch (priority) {
      case 'HIGH':
      case 'CRITICAL': return 'bg-danger';
      case 'MEDIUM': return 'bg-warning text-dark';
      default: return 'bg-secondary';
    }
  }

  statusClass(status: string): string {
    switch (status) {
      case 'UNREAD': return 'bg-primary';
      case 'READ': return 'bg-success';
      case 'DISMISSED': return 'bg-secondary';
      default: return 'bg-secondary';
    }
  }
}
