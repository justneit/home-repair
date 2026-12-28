import type { Coordinates } from '@/features/maps/location';
import type { CustomerContact, QuotationWorker } from '@/features/quotations/types';

export type BookingStatus =
  | 'CONFIRMED'
  | 'ON_THE_WAY'
  | 'ARRIVED'
  | 'IN_PROGRESS'
  | 'AWAITING_CONFIRMATION'
  | 'AWAITING_PAYMENT'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'TERMINATED'
  | 'DISPUTED';

export type BookingAction =
  | 'CREATED'
  | 'CONTACT_REQUESTED'
  | 'CHECKED_IN'
  | 'DEPARTED'
  | 'ARRIVED'
  | 'WORK_STARTED'
  | 'ADJUSTMENT_PROPOSED'
  | 'ADJUSTMENT_APPROVED'
  | 'ADJUSTMENT_REJECTED'
  | 'ADJUSTMENT_WITHDRAWN'
  | 'RESCHEDULE_PROPOSED'
  | 'RESCHEDULE_ACCEPTED'
  | 'RESCHEDULE_REJECTED'
  | 'RESCHEDULE_WITHDRAWN'
  | 'RESCHEDULE_EXPIRED'
  | 'COMPLETION_SUBMITTED'
  | 'COMPLETION_CONFIRMED'
  | 'ISSUE_REPORTED'
  | 'CANCELLED'
  | 'NO_SHOW_REPORTED'
  | 'TERMINATED'
  | 'DISPUTE_OPENED'
  | 'PAYMENT_COMPLETED'
  | 'DISPUTE_RESOLVED'
  | 'SETTLEMENT_REVISED'
  | 'PAYMENT_WAIVED'
  | 'ADMIN_CANCELLED'
  | 'SERVICE_RESUMED';

/** What the current user may do now; computed by the server. */
export type BookingOperation =
  | 'REQUEST_CONTACT'
  | 'DEPART'
  | 'ARRIVE'
  | 'START_WORK'
  | 'PROPOSE_ADJUSTMENT'
  | 'WITHDRAW_ADJUSTMENT'
  | 'SUBMIT_COMPLETION'
  | 'REPORT_CUSTOMER_NO_SHOW'
  | 'TERMINATE'
  | 'RESPOND_ADJUSTMENT'
  | 'CONFIRM_COMPLETION'
  | 'REPORT_ISSUE'
  | 'REPORT_WORKER_NO_SHOW'
  | 'DECLINE_REPAIR'
  | 'PROPOSE_RESCHEDULE'
  | 'RESPOND_RESCHEDULE'
  | 'WITHDRAW_RESCHEDULE'
  | 'CANCEL'
  | 'OPEN_DISPUTE';

export type ActorRole = 'CUSTOMER' | 'WORKER' | 'SYSTEM' | 'ADMIN';
export type ClosureReason =
  | 'INACTIVE'
  | 'CUSTOMER_CANCELLED'
  | 'WORKER_CANCELLED'
  | 'CUSTOMER_NO_SHOW'
  | 'WORKER_NO_SHOW'
  | 'UNABLE_TO_REPAIR'
  | 'ADJUSTMENT_REJECTED'
  | 'CUSTOMER_DECLINED'
  | 'DISPUTE'
  | 'ADMIN_CANCELLED';
export type PaymentStatus = 'NOT_DUE' | 'PENDING' | 'NOT_REQUIRED' | 'PAID';
export type AdjustmentStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN' | 'CANCELLED';
export type RescheduleStatus =
  'EXPIRED' | 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN' | 'CANCELLED';
export type ReportStatus = 'SUBMITTED' | 'CONFIRMED' | 'ISSUE_REPORTED' | 'CLOSED';
export type PhotoPhase = 'BEFORE' | 'AFTER';
export type BookingScope = 'UPCOMING' | 'ACTIVE' | 'HISTORY' | 'ALL';
export type TerminationType = 'UNABLE_TO_REPAIR' | 'ADJUSTMENT_REJECTED';

export interface BookingAppointment {
  /** yyyy-MM-dd, Vietnam time. */
  date: string;
  /** HH:mm:ss, Vietnam time. */
  time: string;
  durationMinutes: number;
  startsAt: string;
  endsAt: string;
}

/** The currently approved price (whole VND); `version` grows with each approved adjustment. */
export interface BookingPrice {
  laborCost: number;
  materialCost: number;
  inspectionFee: number | null;
  total: number;
  version: number;
}

export interface OriginalQuotation {
  id: number;
  revision: number;
  laborCost: number;
  materialCost: number;
  inspectionFee: number | null;
  total: number;
  approach: string;
  notes: string | null;
  acceptedAt: string;
}

/** Worker-only estimate on the approved labor; nothing is collected in this phase. */
export interface BookingEarnings {
  commissionRate: number;
  commissionAmount: number;
  workerProceeds: number;
}

/** Final amounts, fixed when the customer confirms or the service ends with a fee. */
export interface BookingSettlement {
  laborCost: number;
  materialCost: number;
  inspectionFeeCharged: number | null;
  total: number;
  payableAmount: number;
  paymentStatus: PaymentStatus;
  /** Worker views only. */
  commissionRate: number | null;
  commissionAmount: number | null;
  workerProceeds: number | null;
}

export interface BookingAdjustment {
  hasEvidence?: boolean;
  id: number;
  proposalNumber: number;
  status: AdjustmentStatus;
  previousLaborCost: number;
  previousMaterialCost: number;
  previousTotal: number;
  laborCost: number;
  materialCost: number;
  total: number;
  reason: string;
  proposedAt: string;
  decidedAt: string | null;
  decisionNote: string | null;
}

export interface BookingReschedule {
  id: number;
  status: RescheduleStatus;
  proposedBy: ActorRole;
  previousDate: string;
  previousTime: string;
  proposedDate: string;
  proposedTime: string;
  durationMinutes: number;
  reason: string;
  createdAt: string;
  respondedAt: string | null;
  responseNote: string | null;
}

export interface CompletionPhoto {
  id: number;
  phase: PhotoPhase;
  contentType: string;
}

export interface CompletionReport {
  id: number;
  status: ReportStatus;
  workSummary: string;
  notes: string | null;
  warrantyInfo: string | null;
  laborCost: number;
  materialCost: number;
  total: number;
  photos: CompletionPhoto[];
  submittedAt: string;
  reviewedAt: string | null;
  customerFeedback: string | null;
}

export interface BookingEvent {
  id: number;
  action: BookingAction;
  fromStatus: BookingStatus | null;
  toStatus: BookingStatus;
  note: string | null;
  actorRole: ActorRole;
  createdAt: string;
}

export interface BookingMilestones {
  confirmedAt: string;
  departedAt: string | null;
  arrivedAt: string | null;
  startedAt: string | null;
  completionSubmittedAt: string | null;
  customerConfirmedAt: string | null;
  closedAt: string | null;
}

export interface BookingClosure {
  reason: ClosureReason;
  note: string | null;
  closedBy: ActorRole;
  closedAt: string;
}

interface BookingCommon {
  codeExpiresAt?: string | null;
  id: number;
  status: BookingStatus;
  appointment: BookingAppointment;
  price: BookingPrice;
  quotation: OriginalQuotation;
  settlement: BookingSettlement | null;
  paymentStatus: PaymentStatus;
  closure: BookingClosure | null;
  milestones: BookingMilestones;
  adjustments: BookingAdjustment[];
  reschedules: BookingReschedule[];
  reports: CompletionReport[];
  events: BookingEvent[];
  actions: BookingOperation[];
  updatedAt: string;
}

export interface CustomerBooking extends BookingCommon {
  arrivalCode?: string | null;
  destination?: Coordinates | null;
  requestId: number;
  worker: { profile: QuotationWorker; phoneNumber: string };
}

export interface BookingRequestInfo {
  id: number;
  title: string;
  description: string;
  category: { id: number; name: string };
  attachments: { id: number; mediaType: 'IMAGE' | 'VIDEO'; contentType: string }[];
}

export interface WorkerBooking extends BookingCommon {
  earnings: BookingEarnings;
  request: BookingRequestInfo;
  provinceName: string;
  wardName: string;
  destination?: Coordinates | null;
  /** Exact address and phone; hidden after a cancellation. */
  customerContact: CustomerContact | null;
}

export interface WorkerBookingSummary {
  id: number;
  requestId: number;
  title: string;
  category: { id: number; name: string };
  status: BookingStatus;
  appointment: BookingAppointment;
  provinceName: string;
  wardName: string;
  streetAddress: string | null;
  contactName: string | null;
  total: number;
  estimatedProceeds: number;
  adjustmentPending: boolean;
  reschedulePending: boolean;
  closureReason: ClosureReason | null;
}

export interface WorkerBookingOverview {
  upcoming: number;
  active: number;
  history: number;
  today: number;
}

export interface WorkerBookingListParams {
  scope: BookingScope;
  status?: BookingStatus[];
  q?: string;
  /** yyyy-MM-dd, inclusive; at most 62 days apart. */
  from?: string;
  to?: string;
  page: number;
  size: number;
}

export interface AdjustmentPayload {
  evidence?: File;
  laborCost: number;
  materialCost: number;
  reason: string;
}

export interface ReschedulePayload {
  date: string;
  time: string;
  reason: string;
}

export interface CompletionPayload {
  workSummary: string;
  notes: string | null;
  warrantyInfo: string | null;
}
