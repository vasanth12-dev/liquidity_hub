import { Routes } from '@angular/router';
import { authGuard } from './core/auth.guard';

export const routes: Routes = [
  {
    path: 'login',
    loadComponent: () => import('./features/auth/login').then((m) => m.Login),
  },
  {
    path: '',
    loadComponent: () => import('./layout/shell').then((m) => m.Shell),
    canActivate: [authGuard],
    children: [
      { path: 'dashboard', loadComponent: () => import('./features/dashboard/dashboard').then((m) => m.Dashboard) },
      { path: 'entities', loadComponent: () => import('./features/entities/entities').then((m) => m.Entities) },
      { path: 'accounts', loadComponent: () => import('./features/accounts/accounts').then((m) => m.Accounts) },
      { path: 'positions', loadComponent: () => import('./features/positions/positions').then((m) => m.Positions) },
      { path: 'cash-reports', loadComponent: () => import('./features/cash-reports/cash-reports').then((m) => m.CashReports) },
      { path: 'pools', loadComponent: () => import('./features/pools/pools').then((m) => m.Pools) },
      { path: 'placements', loadComponent: () => import('./features/placements/placements').then((m) => m.Placements) },
      { path: 'payments', loadComponent: () => import('./features/payments/payments').then((m) => m.Payments) },
      { path: 'ic-loans', loadComponent: () => import('./features/ic-loans/ic-loans').then((m) => m.IcLoans) },
      { path: 'analytics', loadComponent: () => import('./features/analytics/analytics').then((m) => m.Analytics) },
      { path: 'treasury-reports', loadComponent: () => import('./features/treasury-reports/treasury-reports').then((m) => m.TreasuryReports) },
      { path: 'notifications', loadComponent: () => import('./features/notifications/notifications').then((m) => m.Notifications) },
      { path: 'audit', loadComponent: () => import('./features/audit/audit').then((m) => m.Audit) },
      { path: 'users', loadComponent: () => import('./features/users/users').then((m) => m.Users) },
      { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
    ],
  },
  { path: '**', redirectTo: '' },
];
