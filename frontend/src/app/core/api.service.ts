import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { environment } from '../../environments/environment';
import {
  ApiResponse, Page, UserResponse, EntityResponse, AccountResponse, SignatoryResponse,
  PositionResponse, PositionSummaryResponse, CashReportResponse, PoolResponse, PoolDetailResponse,
  MembershipResponse, SweepResponse, PlacementResponse, RolloverResponse, MaturityLadderResponse,
  PaymentResponse, LoanResponse, LoanDetailResponse, InterestResponse, DashboardResponse,
  PoolUtilResponse, IdleCashResponse, FXExposureResponse, PaymentVolumeResponse,
  TreasuryReportResponse, NotificationResponse, AuditResponse,
} from './models';

/**
 * Thin typed client over the LiquidityHub REST API. Every method unwraps the
 * standard ApiResponse<T> envelope and returns the payload directly.
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly base = environment.apiBaseUrl;

  constructor(private http: HttpClient) {}

  // ---- generic helpers ----
  private get<T>(url: string, params?: Record<string, any>): Observable<T> {
    return this.http
      .get<ApiResponse<T>>(`${this.base}${url}`, { params: this.toParams(params) })
      .pipe(map((r) => r.data));
  }
  private post<T>(url: string, body?: any): Observable<T> {
    return this.http.post<ApiResponse<T>>(`${this.base}${url}`, body ?? {}).pipe(map((r) => r.data));
  }
  private put<T>(url: string, body?: any): Observable<T> {
    return this.http.put<ApiResponse<T>>(`${this.base}${url}`, body ?? {}).pipe(map((r) => r.data));
  }
  private del(url: string): Observable<void> {
    return this.http.delete<void>(`${this.base}${url}`);
  }
  private page(p: number, size = 10): Record<string, any> {
    return { page: p, size };
  }
  private toParams(obj?: Record<string, any>): HttpParams {
    let params = new HttpParams();
    if (obj) {
      Object.entries(obj).forEach(([k, v]) => {
        if (v !== undefined && v !== null && v !== '') {
          params = params.set(k, String(v));
        }
      });
    }
    return params;
  }

  // ---- Users (2.1) ----
  listUsers(page = 0) { return this.get<Page<UserResponse>>('/users', this.page(page)); }
  getUser(id: number) { return this.get<UserResponse>(`/users/${id}`); }
  updateUser(id: number, body: any) { return this.put<UserResponse>(`/users/${id}`, body); }
  activateUser(id: number) { return this.put<void>(`/users/${id}/activate`); }
  deactivateUser(id: number) { return this.put<void>(`/users/${id}/deactivate`); }
  lockUser(id: number) { return this.put<void>(`/users/${id}/lock`); }
  register(body: any) { return this.post<UserResponse>('/auth/register', body); }

  // ---- Audit (2.1) ----
  listAudit(page = 0, size = 15) { return this.get<Page<AuditResponse>>('/audit', this.page(page, size)); }
  auditForEntity(type: string, id: number, page = 0) {
    return this.get<Page<AuditResponse>>(`/audit/entity/${type}/${id}`, this.page(page));
  }

  // ---- Entities (2.2) ----
  listEntities(page = 0) { return this.get<Page<EntityResponse>>('/entities', this.page(page, 50)); }
  getEntity(id: number) { return this.get<EntityResponse>(`/entities/${id}`); }
  entityChildren(id: number) { return this.get<EntityResponse[]>(`/entities/${id}/children`); }
  createEntity(body: any) { return this.post<EntityResponse>('/entities', body); }
  updateEntity(id: number, body: any) { return this.put<EntityResponse>(`/entities/${id}`, body); }
  updateEntityStatus(id: number, status: string) { return this.put<EntityResponse>(`/entities/${id}/status`, { status }); }

  // ---- Accounts (2.2) ----
  listAccounts(page = 0) { return this.get<Page<AccountResponse>>('/accounts', this.page(page, 50)); }
  getAccount(id: number) { return this.get<AccountResponse>(`/accounts/${id}`); }
  createAccount(body: any) { return this.post<AccountResponse>('/accounts', body); }
  updateAccount(id: number, body: any) { return this.put<AccountResponse>(`/accounts/${id}`, body); }
  freezeAccount(id: number) { return this.put<void>(`/accounts/${id}/freeze`); }
  closeAccount(id: number) { return this.put<void>(`/accounts/${id}/close`); }
  signatories(accountId: number) { return this.get<SignatoryResponse[]>(`/accounts/${accountId}/signatories`); }
  addSignatory(accountId: number, body: any) { return this.post<SignatoryResponse>(`/accounts/${accountId}/signatories`, body); }
  revokeSignatory(id: number) { return this.put<void>(`/accounts/signatories/${id}/revoke`); }

  // ---- Positions (2.3) ----
  listPositions(page = 0) { return this.get<Page<PositionResponse>>('/positions', this.page(page, 50)); }
  getPosition(id: number) { return this.get<PositionResponse>(`/positions/${id}`); }
  createPosition(body: any) { return this.post<PositionResponse>('/positions', body); }
  updatePosition(id: number, body: any) { return this.put<PositionResponse>(`/positions/${id}`, body); }
  confirmPosition(id: number) { return this.put<PositionResponse>(`/positions/${id}/confirm`); }
  positionSummary(date: string, entityId?: number) {
    return this.get<PositionSummaryResponse>('/positions/summary', { date, entityId });
  }

  // ---- Cash Reports (2.3) ----
  listCashReports(page = 0) { return this.get<Page<CashReportResponse>>('/reports/cash', this.page(page)); }
  getCashReport(id: number) { return this.get<CashReportResponse>(`/reports/cash/${id}`); }
  generateCashReport(body: any) { return this.post<CashReportResponse>('/reports/cash/generate', body); }
  finaliseCashReport(id: number) { return this.put<CashReportResponse>(`/reports/cash/${id}/finalise`); }

  // ---- Pools (2.4) ----
  listPools(page = 0) { return this.get<Page<PoolResponse>>('/pools', this.page(page, 50)); }
  getPool(id: number) { return this.get<PoolDetailResponse>(`/pools/${id}`); }
  createPool(body: any) { return this.post<PoolResponse>('/pools', body); }
  updatePool(id: number, body: any) { return this.put<PoolResponse>(`/pools/${id}`, body); }
  suspendPool(id: number) { return this.put<void>(`/pools/${id}/suspend`); }
  addMember(poolId: number, body: any) { return this.post<MembershipResponse>(`/pools/${poolId}/members`, body); }
  updateMember(poolId: number, memberId: number, body: any) { return this.put<MembershipResponse>(`/pools/${poolId}/members/${memberId}`, body); }
  removeMember(poolId: number, memberId: number) { return this.del(`/pools/${poolId}/members/${memberId}`); }
  executeSweep(poolId: number) { return this.post<SweepResponse>(`/pools/${poolId}/sweep`); }
  listSweeps(poolId: number, page = 0) { return this.get<Page<SweepResponse>>(`/pools/${poolId}/sweeps`, this.page(page)); }

  // ---- Placements (2.5) ----
  listPlacements(page = 0) { return this.get<Page<PlacementResponse>>('/placements', this.page(page, 50)); }
  getPlacement(id: number) { return this.get<PlacementResponse>(`/placements/${id}`); }
  createPlacement(body: any) { return this.post<PlacementResponse>('/placements', body); }
  approvePlacement(id: number) { return this.put<PlacementResponse>(`/placements/${id}/approve`); }
  withdrawPlacement(id: number) { return this.put<PlacementResponse>(`/placements/${id}/withdraw`); }
  maturityLadder() { return this.get<MaturityLadderResponse>('/placements/maturity-ladder'); }
  createRollover(id: number, body: any) { return this.post<RolloverResponse>(`/placements/${id}/rollover`, body); }
  approveRollover(id: number) { return this.put<RolloverResponse>(`/placements/rollovers/${id}/approve`); }

  // ---- Payments (2.6) ----
  listPayments(page = 0) { return this.get<Page<PaymentResponse>>('/payments', this.page(page, 50)); }
  getPayment(id: number) { return this.get<PaymentResponse>(`/payments/${id}`); }
  createPayment(body: any) { return this.post<PaymentResponse>('/payments', body); }
  authorisePayment(id: number) { return this.put<PaymentResponse>(`/payments/${id}/authorise`); }
  rejectPayment(id: number, rejectionReason: string) { return this.put<PaymentResponse>(`/payments/${id}/reject`, { rejectionReason }); }
  executePayment(id: number) { return this.put<PaymentResponse>(`/payments/${id}/execute`); }
  cancelPayment(id: number) { return this.put<PaymentResponse>(`/payments/${id}/cancel`); }
  pendingPayments(page = 0) { return this.get<Page<PaymentResponse>>('/payments/pending-approval', this.page(page)); }

  // ---- Intercompany Loans (2.6) ----
  listLoans(page = 0) { return this.get<Page<LoanResponse>>('/ic-loans', this.page(page, 50)); }
  getLoan(id: number) { return this.get<LoanDetailResponse>(`/ic-loans/${id}`); }
  createLoan(body: any) { return this.post<LoanResponse>('/ic-loans', body); }
  approveLoan(id: number) { return this.put<LoanResponse>(`/ic-loans/${id}/approve`); }
  repayLoan(id: number, amount: number) { return this.put<LoanResponse>(`/ic-loans/${id}/repay`, { amount }); }
  accrueInterest(id: number, accrualPeriod: string) { return this.post<InterestResponse>(`/ic-loans/${id}/accrue`, { accrualPeriod }); }
  loanInterest(id: number, page = 0) { return this.get<Page<InterestResponse>>(`/ic-loans/${id}/interest`, this.page(page)); }
  settleInterest(id: number, settlementAmount: number) { return this.put<InterestResponse>(`/ic-loans/interest/${id}/settle`, { settlementAmount }); }

  // ---- Analytics (2.7) ----
  dashboard(date: string, entityId?: number) { return this.get<DashboardResponse>('/analytics/dashboard', { date, entityId }); }
  placementLadder() { return this.get<MaturityLadderResponse>('/analytics/placement-ladder'); }
  poolUtilisation() { return this.get<PoolUtilResponse[]>('/analytics/pool-utilisation'); }
  idleCash(date: string, entityId?: number) { return this.get<IdleCashResponse>('/analytics/idle-cash', { date, entityId }); }
  fxExposure(date: string) { return this.get<FXExposureResponse>('/analytics/fx-exposure', { date }); }
  paymentVolume(from: string, to: string) { return this.get<PaymentVolumeResponse>('/analytics/payment-volume', { from, to }); }

  // ---- Treasury Reports (2.7) ----
  listTreasuryReports(page = 0) { return this.get<Page<TreasuryReportResponse>>('/reports/treasury', this.page(page)); }
  getTreasuryReport(id: number) { return this.get<TreasuryReportResponse>(`/reports/treasury/${id}`); }
  generateTreasuryReport(body: any) { return this.post<TreasuryReportResponse>('/reports/treasury/generate', body); }

  // ---- Notifications (2.8) ----
  listNotifications(page = 0) { return this.get<Page<NotificationResponse>>('/notifications', this.page(page)); }
  unreadCount() { return this.get<{ count: number }>('/notifications/unread-count'); }
  markRead(id: number) { return this.put<void>(`/notifications/${id}/read`); }
  dismiss(id: number) { return this.put<void>(`/notifications/${id}/dismiss`); }
  markAllRead() { return this.put<void>('/notifications/read-all'); }
  createNotification(body: any) { return this.post<NotificationResponse>('/notifications', body); }
}
