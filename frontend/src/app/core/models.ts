/** Shared API/domain types mirroring the LiquidityHub backend DTOs. */

export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
  timestamp: string;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
  numberOfElements: number;
  empty: boolean;
}

export type UserRole =
  | 'TREASURY_ADMIN'
  | 'TREASURY_MANAGER'
  | 'TREASURY_ANALYST'
  | 'CASH_OPS'
  | 'IC_LOAN_OFFICER'
  | 'FINANCE_CONTROLLER';

export const ALL_ROLES: UserRole[] = [
  'TREASURY_ADMIN',
  'TREASURY_MANAGER',
  'TREASURY_ANALYST',
  'CASH_OPS',
  'IC_LOAN_OFFICER',
  'FINANCE_CONTROLLER',
];

/* ---- Auth / Users ---- */
export interface LoginResponse {
  token: string;
  userId: number;
  name: string;
  role: UserRole;
  expiresAt: string;
}

export interface UserResponse {
  userId: number;
  name: string;
  email: string;
  role: UserRole;
  phone?: string;
  entityId?: number;
  entityName?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

/* ---- Entities & Accounts ---- */
export interface EntityResponse {
  entityId: number;
  entityName: string;
  registrationNumber?: string;
  country: string;
  currency: string;
  parentEntityId?: number;
  parentEntityName?: string;
  treasuryRegionId?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface AccountResponse {
  accountId: number;
  entityId: number;
  entityName: string;
  bankName: string;
  branchName?: string;
  accountNumber: string;
  iban?: string;
  currency: string;
  accountType: string;
  purpose?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface SignatoryResponse {
  signatoryId: number;
  accountId: number;
  userId: number;
  userName: string;
  authorisationLevel: string;
  effectiveDate: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

/* ---- Positions & Cash Reports ---- */
export interface PositionResponse {
  positionId: number;
  accountId: number;
  accountNumber: string;
  entityId: number;
  entityName: string;
  positionDate: string;
  currency: string;
  openingBalance: number;
  totalCredits: number;
  totalDebits: number;
  closingBalance: number;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface PositionSummaryResponse {
  positionDate: string;
  entityId?: number;
  totalAccounts: number;
  totalOpeningBalance: number;
  totalCredits: number;
  totalDebits: number;
  totalClosingBalance: number;
  closingBalanceByCurrency: Record<string, number>;
}

export interface CashReportResponse {
  reportId: number;
  reportDate: string;
  entityScope: string;
  scopeType: string;
  totalCashInHand: number;
  totalBorrowings: number;
  netCashPosition: number;
  fxExposureSummary?: string;
  generatedById: number;
  generatedByName: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

/* ---- Pools & Sweeps ---- */
export interface PoolResponse {
  poolId: number;
  poolName: string;
  poolType: string;
  headerAccountId: number;
  headerAccountNumber: string;
  currency: string;
  sweepFrequency: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface MembershipResponse {
  membershipId: number;
  poolId: number;
  memberAccountId: number;
  memberAccountNumber: string;
  targetBalance: number;
  minimumBalance: number;
  sweepDirection: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface PoolDetailResponse extends PoolResponse {
  members: MembershipResponse[];
}

export interface SweepResponse {
  sweepId: number;
  poolId: number;
  poolName: string;
  executionDate: string;
  totalSweepAmount: number;
  membersSwept: number;
  headerBalanceAfter: number;
  triggeredByUserId?: number;
  triggeredByUserName?: string;
  status: string;
  createdAt: string;
}

/* ---- Placements ---- */
export interface PlacementResponse {
  placementId: number;
  entityId: number;
  entityName: string;
  bankAccountId: number;
  bankAccountNumber: string;
  placementType: string;
  principal: number;
  currency: string;
  interestRate: number;
  interestBasis: string;
  placementDate: string;
  maturityDate: string;
  expectedInterest: number;
  makerUserId: number;
  makerUserName: string;
  checkerUserId?: number;
  checkerUserName?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface RolloverResponse {
  rolloverId: number;
  placementId: number;
  newPlacementId?: number;
  rolloverDate: string;
  newPrincipal: number;
  newInterestRate: number;
  newMaturityDate: string;
  authorisedById?: number;
  authorisedByName?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface MaturityBucketResponse {
  label: string;
  fromDays: number;
  toDays: number;
  placementCount: number;
  totalPrincipal: number;
  totalExpectedInterest: number;
}

export interface MaturityLadderResponse {
  asOfDate: string;
  totalActivePlacements: number;
  totalPrincipal: number;
  totalExpectedInterest: number;
  buckets: MaturityBucketResponse[];
}

/* ---- Payments ---- */
export interface PaymentResponse {
  instructionId: number;
  instructionReference: string;
  initiatingEntityId: number;
  initiatingEntityName: string;
  payingAccountId: number;
  payingAccountNumber: string;
  payingEntityId: number;
  payingEntityName: string;
  beneficiaryName: string;
  beneficiaryAccountRef: string;
  amount: number;
  currency: string;
  paymentDate: string;
  purpose: string;
  paymentMethod: string;
  makerUserId: number;
  makerUserName: string;
  authorisedById?: number;
  authorisedByName?: string;
  executedById?: number;
  executedByName?: string;
  rejectionReason?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

/* ---- Intercompany Loans ---- */
export interface LoanResponse {
  loanId: number;
  loanReference: string;
  lenderEntityId: number;
  lenderEntityName: string;
  lenderAccountId: number;
  borrowerEntityId: number;
  borrowerEntityName: string;
  borrowerAccountId: number;
  loanAmount: number;
  currency: string;
  interestRate: number;
  valueDate: string;
  maturityDate: string;
  outstandingBalance: number;
  totalRepaid: number;
  makerUserId: number;
  makerUserName: string;
  checkerUserId?: number;
  checkerUserName?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface InterestResponse {
  interestId: number;
  loanId: number;
  accrualPeriod: string;
  accruedAmount: number;
  settledAmount: number;
  settlementDate?: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface LoanDetailResponse extends LoanResponse {
  totalAccruedInterest: number;
  totalSettledInterest: number;
  interestAccruals: InterestResponse[];
}

/* ---- Analytics & Treasury Reports ---- */
export interface DashboardResponse {
  asOfDate: string;
  entityId?: number;
  totalAccounts: number;
  totalClosingBalance: number;
  closingBalanceByCurrency: Record<string, number>;
  activePlacementCount: number;
  activePlacementPrincipal: number;
  activeLoanCount: number;
  totalLoanOutstanding: number;
  pendingPaymentCount: number;
}

export interface PoolUtilResponse {
  poolId: number;
  poolName: string;
  headerAccountId: number;
  activeMemberCount: number;
  totalTargetBalance: number;
  totalMemberBalance: number;
  utilisationPercent: number;
}

export interface IdleCashResponse {
  asOfDate: string;
  entityId?: number;
  idleAccountCount: number;
  totalIdleCash: number;
  idleCashByCurrency: Record<string, number>;
}

export interface FXExposureResponse {
  asOfDate: string;
  currencyCount: number;
  exposureByCurrency: Record<string, number>;
}

export interface PaymentVolumeResponse {
  periodFrom: string;
  periodTo: string;
  totalCount: number;
  totalAmount: number;
  countByStatus: Record<string, number>;
  amountByCurrency: Record<string, number>;
}

export interface TreasuryReportResponse {
  reportId: number;
  reportReference: string;
  reportType: string;
  scopeType: string;
  entityScope?: string;
  periodFrom: string;
  periodTo: string;
  metrics: string;
  generatedById: number;
  generatedByName: string;
  generatedAt: string;
  createdAt: string;
  updatedAt: string;
}

/* ---- Notifications & Audit ---- */
export interface NotificationResponse {
  notificationId: number;
  userId: number;
  title: string;
  message: string;
  category: string;
  priority: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface AuditResponse {
  auditId: number;
  userId: number;
  userEmail: string;
  action: string;
  entityType: string;
  recordId?: number;
  oldValue?: string;
  newValue?: string;
  ipAddress?: string;
  outcome: string;
  createdAt: string;
}
