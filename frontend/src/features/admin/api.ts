import { apiClient } from '@/services/api-client';

/** Every admin-system query lives under ['admin-system']. */
export const adminKeys = {
  all: ['admin-system'] as const,
  dashboard: (from: string, to: string) => ['admin-system', 'dashboard', from, to] as const,
  report: (kind: string, params: ReportParams) => ['admin-system', 'report', kind, params] as const,
  users: (params: UserFilter) => ['admin-system', 'users', params] as const,
  user: (id: number) => ['admin-system', 'user', id] as const,
  requests: (params: OperationFilter) => ['admin-system', 'requests', params] as const,
  request: (id: number) => ['admin-system', 'request', id] as const,
  bookings: (params: OperationFilter) => ['admin-system', 'bookings', params] as const,
  booking: (id: number) => ['admin-system', 'booking', id] as const,
  disputes: (params: DisputeFilter) => ['admin-system', 'disputes', params] as const,
  dispute: (id: number) => ['admin-system', 'dispute', id] as const,
  settings: ['admin-system', 'settings'] as const,
  settingHistory: (key: string) => ['admin-system', 'settings', 'history', key] as const,
  audit: (params: AuditFilter) => ['admin-system', 'audit', params] as const,
  auditFacets: ['admin-system', 'audit', 'facets'] as const,
};

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// --- reports and dashboard --------------------------------------------------------------------------

export type Unit = 'COUNT' | 'VND' | 'PERCENT' | 'HOURS' | 'RATING' | 'TEXT';

export interface Metric {
  key: string;
  label: string;
  unit: Unit;
  value: number | null;
  previous: number | null;
  note: string | null;
}

export interface Series {
  key: string;
  title: string;
  unit: Unit;
  labels: string[];
  lines: { key: string; label: string; values: number[] }[];
}

export interface ReportTable {
  key: string;
  title: string;
  columns: { key: string; label: string; unit: Unit }[];
  rows: (string | number | null)[][];
}

export interface Report {
  kind: string;
  title: string;
  from: string;
  to: string;
  granularity: string | null;
  metrics: Metric[];
  series: Series[];
  tables: ReportTable[];
  notes: string[];
}

export interface ReportParams {
  from?: string;
  to?: string;
  granularity?: string;
  categoryId?: string;
  province?: string;
  status?: string;
}

export interface Slice {
  key: string;
  label: string;
  count: number;
}

export interface Task {
  key: string;
  label: string;
  count: number;
  link: string;
  urgent: boolean;
}

export interface Activity {
  type: 'USER' | 'REQUEST' | 'BOOKING' | 'DISPUTE' | 'ADMIN';
  title: string;
  detail: string | null;
  at: string;
  link: string;
}

export interface Dashboard {
  from: string;
  to: string;
  previousFrom: string;
  previousTo: string;
  kpis: Metric[];
  snapshot: Metric[];
  trend: Series;
  categories: Slice[];
  bookingStatuses: Slice[];
  tasks: Task[];
  activity: Activity[];
}

// --- users ----------------------------------------------------------------------------------------

export interface UserRow {
  id: number;
  fullName: string;
  email: string | null;
  phoneNumber: string | null;
  role: 'CUSTOMER' | 'WORKER' | 'ADMIN';
  status: string;
  createdAt: string;
  workerProfileId: number | null;
  verificationStatus: string | null;
  availability: string | null;
  averageRating: number | null;
  reviewCount: number;
  debt: number;
  activeBookings: number;
  openCases: number;
  warnings: number;
}

export interface UserFilter {
  q?: string;
  role?: string;
  status?: string;
  verification?: string;
  availability?: string;
  debtOnly?: boolean;
  from?: string;
  to?: string;
  sort?: string;
  page: number;
}

export interface BookingBrief {
  id: number;
  requestId: number;
  title: string;
  status: string;
  paymentStatus: string;
  counterpart: string;
  amount: number | null;
  confirmedAt: string | null;
}

export interface UserDetail {
  account: UserRow;
  googleLinked: boolean;
  activity: {
    serviceRequests: number;
    openServiceRequests: number;
    bookings: number;
    completedBookings: number;
    cancelledBookings: number;
    disputes: number;
    lastSignInAt: string | null;
  };
  worker: {
    profileId: number;
    verificationStatus: string;
    availability: string;
    currentApplicationId: number | null;
    approvedApplicationId: number | null;
    approvedAt: string | null;
    averageRating: number | null;
    reviewCount: number;
    completedBookings: number;
    completionRate: number | null;
    wallet: {
      walletId: number;
      status: string;
      available: number;
      pending: number;
      deposit: number;
      locked: number;
      debt: number;
      reserved: number;
      overdueDebt: number;
    } | null;
  } | null;
  actions: {
    id: number;
    action: 'SUSPENDED' | 'RESTORED' | 'WARNING';
    reason: string;
    adminName: string | null;
    disputeCaseId: number | null;
    at: string;
  }[];
  activeBookings: BookingBrief[];
  recentBookings: BookingBrief[];
  recentRequests: {
    id: number;
    title: string;
    category: string;
    status: string;
    province: string | null;
    createdAt: string;
  }[];
  disputes: {
    id: number;
    bookingId: number;
    category: string;
    status: string;
    openedByRole: string;
    at: string;
  }[];
}

// --- service operations ---------------------------------------------------------------------------

export interface OperationFilter {
  q?: string;
  status?: string;
  paymentStatus?: string;
  categoryId?: string;
  province?: string;
  disputedOnly?: boolean;
  from?: string;
  to?: string;
  page: number;
}

export interface RequestRow {
  id: number;
  title: string;
  category: string;
  customerName: string;
  customerId: number;
  provinceName: string | null;
  wardName: string | null;
  status: string;
  quotations: number;
  bookingId: number | null;
  createdAt: string;
  firstQuotationAt: string | null;
}

export interface HistoryEntry {
  action: string;
  fromStatus: string | null;
  toStatus: string | null;
  note: string | null;
  actor: string | null;
  role: string | null;
  at: string;
}

export interface QuotationRow {
  id: number;
  workerProfileId: number;
  workerName: string;
  status: string;
  closedReason: string | null;
  laborCost: number;
  materialCost: number;
  inspectionFee: number | null;
  estimatedTotal: number;
  commissionRateBps: number;
  approach: string;
  appointmentDate: string;
  appointmentTime: string;
  durationMinutes: number;
  notes: string | null;
  submittedAt: string;
}

export interface BookingRow {
  id: number;
  requestId: number;
  title: string;
  category: string;
  customerName: string;
  customerId: number;
  workerName: string;
  workerUserId: number;
  status: string;
  paymentStatus: string;
  closureReason: string | null;
  provinceName: string | null;
  appointmentDate: string;
  appointmentTime: string;
  agreedTotal: number;
  finalTotal: number | null;
  confirmedAt: string;
  closedAt: string | null;
  openCases: number;
}

export interface RequestDetail {
  request: RequestRow;
  description: string;
  scheduleType: string;
  preferredDate: string | null;
  preferredTime: string | null;
  estimatedBudget: number | null;
  streetAddress: string | null;
  cancellationReason: string | null;
  attachments: {
    id: number;
    mediaType: string;
    contentType: string;
    filename: string;
    sizeBytes: number;
  }[];
  history: HistoryEntry[];
  quotations: QuotationRow[];
  bookings: BookingRow[];
}

export interface BookingDetail {
  inspectionStats?: { inspected: number; increases: number; stopped: number };
  booking: BookingRow;
  wardName: string | null;
  streetAddress: string | null;
  durationMinutes: number;
  laborCost: number;
  materialCost: number;
  inspectionFee: number | null;
  priceVersion: number;
  commissionRateBps: number;
  finalLaborCost: number | null;
  finalMaterialCost: number | null;
  inspectionFeeCharged: number | null;
  commissionAmount: number | null;
  workerProceeds: number | null;
  closureNote: string | null;
  closedByRole: string | null;
  quotation: QuotationRow | null;
  timeline: HistoryEntry[];
  adjustments: {
    id: number;
    number: number;
    status: string;
    previousTotal: number;
    laborCost: number;
    materialCost: number;
    total: number;
    reason: string;
    proposedAt: string;
    decidedAt: string | null;
    decisionNote: string | null;
  }[];
  reschedules: {
    id: number;
    status: string;
    proposedByRole: string;
    previousDate: string;
    previousTime: string;
    proposedDate: string;
    proposedTime: string;
    reason: string;
    createdAt: string;
    respondedAt: string | null;
  }[];
  reports: {
    id: number;
    status: string;
    workSummary: string;
    notes: string | null;
    warrantyInfo: string | null;
    laborCost: number;
    materialCost: number;
    total: number;
    submittedAt: string;
    reviewedAt: string | null;
    customerFeedback: string | null;
    photos: { id: number; phase: string }[];
  }[];
  payment: {
    payment: {
      invoiceId: number;
      status: string;
      paymentMethod: string | null;
      totalAmount: number;
      commissionAmount: number;
      paidAmount: number;
      refundedAmount: number;
      receiptNumber: string | null;
      issuedAt: string;
      paidAt: string | null;
    };
    refunds: { id: number; amount: number; status: string; method: string }[];
    disputes: { id: number; status: string; stage: string; outcome: string | null }[];
  } | null;
  review: {
    id: number;
    rating: number;
    feedback: string;
    hidden: boolean;
    response: string | null;
    createdAt: string;
  } | null;
  cases: {
    id: number;
    category: string;
    status: string;
    openedByRole: string;
    outcome: string | null;
    createdAt: string;
  }[];
  cancellable: boolean;
}

// --- disputes -------------------------------------------------------------------------------------

export interface DisputeFilter {
  q?: string;
  status?: string;
  category?: string;
  openedBy?: string;
  mine?: boolean;
  from?: string;
  to?: string;
  page: number;
}

export interface CaseRow {
  id: number;
  bookingId: number;
  title: string;
  category: string;
  status: string;
  openedByRole: string;
  customerName: string;
  workerName: string;
  serviceSuspended: boolean;
  paymentHeld: boolean;
  evidenceDueAt: string | null;
  evidenceOverdue: boolean;
  assignedAdmin: string | null;
  outcome: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CaseParty {
  userId: number;
  name: string;
  role: string;
  accountStatus: string;
  warnings: number;
  casesAsParty: number;
  activeBookings: number;
}

export interface CaseEntry {
  id: number;
  authorRole: string;
  authorName: string | null;
  kind: string;
  visibility: string;
  body: string | null;
  fromStatus: string | null;
  toStatus: string | null;
  createdAt: string;
}

export interface CaseDetail {
  row: CaseRow;
  description: string;
  desiredOutcome: string | null;
  bookingStatusAtOpen: string;
  evidenceRequestedFrom: string | null;
  resolutionSummary: string | null;
  resolutionActions: string | null;
  resolvedBy: string | null;
  resolvedAt: string | null;
  closedAt: string | null;
  revision: number;
  customer: CaseParty;
  worker: CaseParty;
  entries: CaseEntry[];
  attachments: {
    id: number;
    entryId: number;
    uploaderRole: string;
    contentType: string;
    sizeBytes: number;
  }[];
  paymentDispute: {
    id: number;
    invoiceId: number;
    stage: string;
    status: string;
    reason: string;
    heldAmount: number;
    outcome: string | null;
  } | null;
  booking: BookingDetail;
  chatAvailable: boolean;
  options: {
    bookingStatus: string;
    bookingDecisionRequired: boolean;
    bookingActions: string[];
    paymentDecisionRequired: boolean;
    paymentStage: string | null;
    paymentOutcomes: string[];
    cashPending: boolean;
  };
}

export interface Resolution {
  revision: number;
  outcome: string;
  summary: string;
  booking: {
    action: string;
    laborCost?: number;
    materialCost?: number;
    inspectionOnly?: boolean;
  } | null;
  payment: {
    outcome: string;
    laborCost?: number;
    materialCost?: number;
    inspectionOnly?: boolean;
    refundCommissionable?: number;
    refundMaterial?: number;
    confirmCash?: boolean;
  } | null;
  sanction: { target: string; kind: string } | null;
}

// --- settings and audit ---------------------------------------------------------------------------

export interface Setting {
  key: string;
  group: string;
  unit: string;
  value: number;
  defaultValue: number;
  min: number;
  max: number;
  overridden: boolean;
  version: number;
  lenientOnDecrease: boolean;
  updatedBy: string | null;
  updatedAt: string | null;
}

export interface SettingChange {
  id: number;
  key: string;
  previousValue: string;
  newValue: string;
  reason: string;
  adminName: string | null;
  effectiveAt: string;
}

export interface AuditFilter {
  category?: string;
  action?: string;
  resourceType?: string;
  resourceId?: string;
  adminId?: string;
  q?: string;
  from?: string;
  to?: string;
  page: number;
}

export interface AuditRow {
  id: number;
  adminId: number | null;
  adminName: string | null;
  action: string;
  category: string;
  resourceType: string;
  resourceId: number | null;
  reason: string | null;
  before: string | null;
  after: string | null;
  outcome: string;
  source: string | null;
  createdAt: string;
}

export interface AuditFacets {
  actions: string[];
  resourceTypes: string[];
  admins: { id: number; name: string }[];
}

// --- calls ----------------------------------------------------------------------------------------

const ADMIN = '/v1/admin';

/** Drops empty filter values so the URL only carries what the user chose. */
export function clean<T extends object>(params: T) {
  return Object.fromEntries(
    Object.entries(params).filter(
      ([, value]) => value !== '' && value !== undefined && value !== false,
    ),
  );
}

async function get<T>(url: string, params?: object) {
  return (await apiClient.get<T>(url, { params: params ? clean(params) : undefined })).data;
}

async function post<T>(url: string, body?: unknown) {
  return (await apiClient.post<T>(url, body)).data;
}

export const adminApi = {
  dashboard: (from: string, to: string) => get<Dashboard>(`${ADMIN}/dashboard`, { from, to }),
  report: (kind: string, params: ReportParams) => get<Report>(`${ADMIN}/reports/${kind}`, params),
  exportReport: async (kind: string, params: ReportParams) => {
    const response = await apiClient.get<Blob>(`${ADMIN}/reports/${kind}/export`, {
      params: clean(params),
      responseType: 'blob',
    });
    return response.data;
  },
  users: (params: UserFilter) => get<Page<UserRow>>(`${ADMIN}/users`, params),
  user: (id: number) => get<UserDetail>(`${ADMIN}/users/${id}`),
  suspend: (id: number, reason: string) =>
    post<UserDetail>(`${ADMIN}/users/${id}/suspend`, { reason }),
  restore: (id: number, reason: string) =>
    post<UserDetail>(`${ADMIN}/users/${id}/restore`, { reason }),
  warn: (id: number, reason: string) =>
    post<UserDetail>(`${ADMIN}/users/${id}/warnings`, { reason }),
  requests: (params: OperationFilter) => get<Page<RequestRow>>(`${ADMIN}/service-requests`, params),
  request: (id: number) => get<RequestDetail>(`${ADMIN}/service-requests/${id}`),
  bookings: (params: OperationFilter) => get<Page<BookingRow>>(`${ADMIN}/bookings`, params),
  booking: (id: number) => get<BookingDetail>(`${ADMIN}/bookings/${id}`),
  cancelBooking: (id: number, reason: string) =>
    post<BookingDetail>(`${ADMIN}/bookings/${id}/cancel`, { reason }),
  disputes: (params: DisputeFilter) =>
    get<{ page: Page<CaseRow>; counts: Record<string, number> }>(`${ADMIN}/disputes`, params),
  dispute: (id: number) => get<CaseDetail>(`${ADMIN}/disputes/${id}`),
  reviewDispute: (id: number, revision: number) =>
    post<CaseDetail>(`${ADMIN}/disputes/${id}/review`, { revision }),
  requestEvidence: (id: number, body: { revision: number; from: string; message: string }) =>
    post<CaseDetail>(`${ADMIN}/disputes/${id}/evidence-requests`, body),
  noteDispute: (id: number, body: string) =>
    post<CaseDetail>(`${ADMIN}/disputes/${id}/notes`, { body }),
  resolveDispute: (id: number, body: Resolution) =>
    post<CaseDetail>(`${ADMIN}/disputes/${id}/resolution`, body),
  closeDispute: (id: number, revision: number, note?: string) =>
    post<CaseDetail>(`${ADMIN}/disputes/${id}/close`, { revision, note }),
  settings: () => get<Setting[]>(`${ADMIN}/settings`),
  changeSetting: (key: string, body: { value: number; expectedVersion: number; reason: string }) =>
    (async () => (await apiClient.put<Setting>(`${ADMIN}/settings/${key}`, body)).data)(),
  settingHistory: (key: string) => get<SettingChange[]>(`${ADMIN}/settings/history`, { key }),
  audit: (params: AuditFilter) => get<Page<AuditRow>>(`${ADMIN}/audit-logs`, params),
  auditFacets: () => get<AuditFacets>(`${ADMIN}/audit-logs/facets`),
};

/** URL of a private file served to administrators (fetched as a blob by BlobImage). */
export const adminFiles = {
  requestAttachment: (id: number) => `${ADMIN}/service-requests/attachments/${id}`,
  completionPhoto: (id: number) => `${ADMIN}/bookings/photos/${id}`,
  evidence: (caseId: number, attachmentId: number) =>
    `${ADMIN}/disputes/${caseId}/attachments/${attachmentId}`,
};
