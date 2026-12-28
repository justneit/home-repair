import type { BookingStatus } from '@/features/bookings/types';

export type ServiceRequestStatus =
  | 'OPEN'
  | 'EXPIRED'
  | 'ASSIGNED'
  | 'IN_PROGRESS'
  | 'AWAITING_PAYMENT'
  | 'COMPLETED'
  | 'WORKER_CANCELLED'
  | 'CANCELLED'
  | 'TERMINATED'
  | 'DISPUTED';
export type ScheduleType = 'ASAP' | 'TODAY' | 'SPECIFIC' | 'FLEXIBLE';
export type ServiceRequestAction =
  | 'CREATED'
  | 'EXPIRED'
  | 'UPDATED'
  | 'CANCELLED'
  | 'WORKER_ASSIGNED'
  | 'SERVICE_STARTED'
  | 'WORK_CONFIRMED'
  | 'BOOKING_CANCELLED'
  | 'SERVICE_TERMINATED'
  | 'DISPUTE_OPENED'
  | 'REOPENED'
  | 'COMPLETED';

export interface RequestSchedule {
  type: ScheduleType;
  /** yyyy-MM-dd, Vietnam time. */
  preferredDate: string | null;
  /** HH:mm:ss, Vietnam time. */
  preferredTime: string | null;
}

export interface RequestAttachment {
  id: number;
  mediaType: 'IMAGE' | 'VIDEO';
  contentType: string;
  originalFilename: string;
  sizeBytes: number;
}

export interface RequestEvent {
  id: number;
  action: ServiceRequestAction;
  fromStatus: ServiceRequestStatus | null;
  toStatus: ServiceRequestStatus;
  note: string | null;
  createdAt: string;
}

export interface RequestAddress {
  sourceAddressId: number | null;
  contactName: string;
  contactPhone: string;
  provinceCode: string;
  provinceName: string;
  wardCode: string;
  wardName: string;
  streetAddress: string;
  notes: string | null;
  latitude?: number | null;
  longitude?: number | null;
}

/** Latest booking of a request, for the list (null before a quotation is accepted). */
export interface RequestProgress {
  bookingId: number;
  bookingStatus: BookingStatus;
  appointmentDate: string;
  appointmentTime: string;
  /** The customer has something to decide (completion, price or appointment change). */
  actionRequired: boolean;
}

export interface ServiceRequestSummary {
  id: number;
  title: string;
  status: ServiceRequestStatus;
  category: { id: number; name: string };
  provinceName: string;
  wardName: string;
  schedule: RequestSchedule;
  estimatedBudget: number | null;
  attachmentCount: number;
  /** Quotations waiting for the customer's decision. */
  activeQuotationCount: number;
  progress: RequestProgress | null;
  createdAt: string;
}

export interface ServiceRequestDetail {
  id: number;
  title: string;
  description: string;
  status: ServiceRequestStatus;
  /** False while quotations are active: cancel and recreate the request instead. */
  editable: boolean;
  cancellable: boolean;
  /** The worker cancelled before the service: the customer may receive quotations again. */
  reopenable: boolean;
  expiresAt?: string | null;
  activeQuotationCount: number;
  assignedWorkerProfileId: number | null;
  acceptedQuotationId: number | null;
  assignedAt: string | null;
  category: { id: number; name: string };
  schedule: RequestSchedule;
  estimatedBudget: number | null;
  address: RequestAddress;
  attachments: RequestAttachment[];
  events: RequestEvent[];
  cancellationReason: string | null;
  cancelledAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

/** JSON part `data` of create/update. */
export interface ServiceRequestPayload {
  clientRequestId?: string;
  categoryId: number;
  title: string;
  description: string;
  addressId: number | null;
  scheduleType: ScheduleType;
  preferredDate: string | null;
  preferredTime: string | null;
  estimatedBudget: number | null;
  removedAttachmentIds?: number[];
}

export interface RequestListParams {
  status?: ServiceRequestStatus[];
  q?: string;
  page: number;
  size: number;
}
