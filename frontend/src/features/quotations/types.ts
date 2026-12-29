import type {
  Page,
  RequestSchedule,
  ScheduleType,
  ServiceRequestStatus,
} from '@/features/service-requests/types';
import type { Availability, ServiceArea } from '@/features/worker-profile/api/worker-profile-api';
import type { CategorySummary } from '@/features/worker-verification/types/verification';

export type { Page };

export type QuotationStatus = 'SUBMITTED' | 'WITHDRAWN' | 'ACCEPTED' | 'CLOSED';
export type QuotationClosedReason =
  | 'EXPIRED'
  | 'REQUEST_EXPIRED'
  | 'ANOTHER_ACCEPTED'
  | 'CUSTOMER_REJECTED'
  | 'REQUEST_CANCELLED'
  | 'BOOKING_CANCELLED';
export type QuotationAction = 'SUBMITTED' | 'UPDATED' | 'WITHDRAWN' | 'ACCEPTED' | 'CLOSED';
export type EligibilityIssue =
  | 'ACCOUNT_INACTIVE'
  | 'NOT_APPROVED'
  | 'UNAVAILABLE'
  | 'NO_CATEGORIES'
  | 'NO_SERVICE_AREAS'
  | 'NOT_MATCHING'
  | 'REQUEST_CLOSED'
  | 'EXPIRED'
  | 'FINANCIAL_RESTRICTION'
  | 'SCHEDULE_CONFLICT';
export type JobSort = 'RECOMMENDED' | 'NEWEST' | 'BUDGET_DESC' | 'FEWEST_QUOTATIONS';
export type QuotedFilter = 'ALL' | 'QUOTED' | 'NOT_QUOTED';
export type QuotationSort =
  'RECOMMENDED' | 'DISTANCE' | 'EXPERIENCE' | 'RATING' | 'PRICE' | 'APPOINTMENT' | 'NEWEST';

/** Whole VND. `inspectionFee` applies only if the customer declines the repair. */
export interface QuotationPrice {
  laborCost: number;
  materialCost: number;
  inspectionFee: number | null;
  estimatedTotal: number;
}

/** Worker-only estimate; nothing is deducted or collected yet. */
export interface QuotationCommission {
  rate: number;
  commissionAmount: number;
  workerProceeds: number;
}

export interface QuotationAppointment {
  /** yyyy-MM-dd, Vietnam time. */
  date: string;
  /** HH:mm:ss, Vietnam time. */
  time: string;
  durationMinutes: number;
}

export interface Category {
  id: number;
  name: string;
}

/** Approximate request data shown to workers (no customer identity or exact address). */
export interface RequestInfo {
  id: number;
  title: string;
  status: ServiceRequestStatus;
  category: Category;
  provinceName: string;
  wardName: string;
  schedule: RequestSchedule;
  estimatedBudget: number | null;
}

export interface CustomerContact {
  contactName: string;
  contactPhone: string;
  streetAddress: string;
  wardName: string;
  provinceName: string;
  notes: string | null;
}

export interface QuotationEvent {
  id: number;
  action: QuotationAction;
  fromStatus: QuotationStatus | null;
  toStatus: QuotationStatus;
  revision: number;
  price: QuotationPrice;
  appointment: QuotationAppointment;
  note: string | null;
  createdAt: string;
}

export interface MyQuotation {
  id: number;
  status: QuotationStatus;
  revision: number;
  estimatedTotal: number;
}

export interface JobSummary {
  relevantExperience?: boolean;
  id: number;
  title: string;
  descriptionPreview: string;
  category: Category;
  provinceName: string;
  wardName: string;
  schedule: RequestSchedule;
  estimatedBudget: number | null;
  photoCount: number;
  videoCount: number;
  quotationCount: number;
  myQuotation: MyQuotation | null;
  createdAt: string;
}

export interface JobAttachment {
  id: number;
  mediaType: 'IMAGE' | 'VIDEO';
  contentType: string;
  sizeBytes: number;
}

export interface JobDetail {
  id: number;
  title: string;
  description: string;
  status: ServiceRequestStatus;
  category: Category;
  provinceName: string;
  wardName: string;
  schedule: RequestSchedule;
  estimatedBudget: number | null;
  attachments: JobAttachment[];
  hiddenVideoCount: number;
  quotationCount: number;
  canQuote: boolean;
  quoteBlockedReason: EligibilityIssue | null;
  myQuotation: MyQuotation | null;
  assignedToMe: boolean;
  customerContact: CustomerContact | null;
  createdAt: string;
  updatedAt: string;
}

export interface JobEligibility {
  eligible: boolean;
  availability: Availability;
  categories: CategorySummary[];
  serviceAreas: ServiceArea[];
  issues: EligibilityIssue[];
}

export interface JobListParams {
  q?: string;
  categoryId?: number;
  scheduleType?: ScheduleType;
  quoted: QuotedFilter;
  sort: JobSort;
  page: number;
  size: number;
}

export interface WorkerQuotationSummary {
  id: number;
  status: QuotationStatus;
  closedReason: QuotationClosedReason | null;
  revision: number;
  price: QuotationPrice;
  commission: QuotationCommission;
  appointment: QuotationAppointment;
  request: RequestInfo;
  submittedAt: string;
  updatedAt: string;
}

export interface WorkerQuotationDetail extends WorkerQuotationSummary {
  editable: boolean;
  approach: string;
  notes: string | null;
  withdrawalReason: string | null;
  customerContact: CustomerContact | null;
  events: QuotationEvent[];
  withdrawnAt: string | null;
  acceptedAt: string | null;
  closedAt: string | null;
}

export interface QuotationWorker {
  profileId: number;
  displayName: string;
  yearsOfExperience: number | null;
  verified: boolean;
  publicProfile: boolean;
  hasProfilePhoto: boolean;
  availability: Availability;
}

export interface CustomerQuotation {
  match?: import('@/features/matching/Recommendations').Match | null;
  recommended?: boolean;
  id: number;
  status: QuotationStatus;
  closedReason: QuotationClosedReason | null;
  revision: number;
  price: QuotationPrice;
  appointment: QuotationAppointment;
  approach: string;
  notes: string | null;
  worker: QuotationWorker;
  acceptable: boolean;
  unavailableReason: EligibilityIssue | null;
  submittedAt: string;
  updatedAt: string;
  acceptedAt: string | null;
}

export interface PricingPolicy {
  commissionRate: number;
  commissionBase: 'LABOR';
}

/** Body of submitting or editing a quotation. */
export interface QuotationPayload {
  laborCost: number;
  materialCost: number;
  inspectionFee: number | null;
  approach: string;
  appointmentDate: string;
  appointmentTime: string;
  estimatedDurationMinutes: number;
  notes: string | null;
}
