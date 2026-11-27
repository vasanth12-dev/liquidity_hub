import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from '../core/auth.service';

interface NavItem {
  path: string;
  label: string;
  icon: string;
}

@Component({
  selector: 'app-shell',
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './shell.html',
})
export class Shell {
  readonly nav: NavItem[] = [
    { path: '/dashboard', label: 'Dashboard', icon: ' ' },
    { path: '/entities', label: 'Entities', icon: ' ' },
    { path: '/accounts', label: 'Bank Accounts', icon: ' ' },
    { path: '/positions', label: 'Cash Positions', icon: ' ' },
    { path: '/cash-reports', label: 'Cash Reports', icon: ' ' },
    { path: '/pools', label: 'Cash Pools', icon: ' ' },
    { path: '/placements', label: 'Placements', icon: ' ' },
    { path: '/payments', label: 'Payments', icon: ' ' },
    { path: '/ic-loans', label: 'IC Loans', icon: ' ' },
    { path: '/analytics', label: 'Analytics', icon: ' ' },
    { path: '/treasury-reports', label: 'Treasury Reports', icon: ' ' },
    { path: '/notifications', label: 'Notifications', icon: ' ' },
  ];

  constructor(public auth: AuthService, private router: Router) {}

  get adminNav(): NavItem[] {
    const items: NavItem[] = [];
    if (this.auth.hasAnyRole('TREASURY_ADMIN', 'FINANCE_CONTROLLER')) {
      items.push({ path: '/audit', label: 'Audit Trail', icon: ' ' });
    }
    if (this.auth.hasAnyRole('TREASURY_ADMIN')) {
      items.push({ path: '/users', label: 'Users', icon: '👤' });
    }
    return items;
  }

  logout(): void {
    this.auth.logout();
    this.router.navigate(['/login']);
  }
}
