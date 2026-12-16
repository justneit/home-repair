import type { AccountStatus, VerificationStatus } from '@/features/auth/types/auth';

export type { VerificationStatus };

export type DocumentType =
  'PROFILE_PHOTO' | 'ID_CARD_FRONT' | 'ID_CARD_BACK' | 'PORTRAIT' | 'CERTIFICATE';

export type VerificationAction = 'SUBMITTED' | 'APPROVED' | 'REJECTED' | 'REVOKED';

export interface VerificationDocument {
  id: number;
  type: DocumentType;
  contentType: string;
  sizeBytes: number;
  originalFilename: string;
}

export interface CategorySummary {
  id: number;
  name: string;
  active: boolean;
}

export interface Person {
  id: number;
  fullName: string;
}

export interface VerificationApplication {
  id: number;
  status: Exclude<VerificationStatus, 'UNVERIFIED'>;
  fullName: string;
  dateOfBirth: string;
  residentialAddress: string;
  yearsOfExperience: number;
  introduction: string;
  serviceCategories: CategorySummary[];
  serviceAreas: string[];
  documents: VerificationDocument[];
  submittedAt: string;
  reviewedAt?: string;
  reviewedBy?: Person;
  rejectionReason?: string;
  revokedAt?: string;
  revokedBy?: Person;
  revocationReason?: string;
}

export interface VerificationEvent {
  id: number;
  action: VerificationAction;
  fromStatus: VerificationStatus;
  toStatus: VerificationStatus;
  reason?: string;
  applicationId?: number;
  actor?: Person;
  createdAt: string;
}

export interface WorkerVerificationOverview {
  status: VerificationStatus;
  canSubmit: boolean;
  fullName: string;
  currentApplication: VerificationApplication | null;
  history: VerificationEvent[];
}

export interface WorkerProfile {
  fullName: string;
  verificationStatus: VerificationStatus;
  approvedAt: string | null;
  yearsOfExperience: number;
  introduction: string;
  serviceCategories: CategorySummary[];
  serviceAreas: string[];
  profilePhotoDocumentId: number | null;
}

/** JSON part shared by registration and resubmission. */
export interface ApplicationPayload {
  fullName: string;
  serviceCategoryIds: number[];
  yearsOfExperience: number;
  introduction: string;
  serviceAreas: string[];
  dateOfBirth: string;
  residentialAddress: string;
  identityDocumentConsent: boolean;
}

export interface WorkerRegistrationPayload extends ApplicationPayload {
  email: string;
  phoneNumber: string;
  password: string;
  /** From verifying the email code in step 1. */
  emailVerificationToken: string;
}

export interface ApplicationFiles {
  profilePhoto?: File | null;
  idCardFront?: File | null;
  idCardBack?: File | null;
  portrait?: File | null;
  certificates?: File[];
}

export interface AdminApplicationSummary {
  applicationId: number;
  userId: number;
  fullName: string;
  email: string;
  phoneNumber: string;
  status: Exclude<VerificationStatus, 'UNVERIFIED'>;
  yearsOfExperience: number;
  serviceCategories: string[];
  submittedAt: string;
  reviewedAt: string | null;
}

export interface AdminApplicationDetail {
  worker: {
    userId: number;
    fullName: string;
    email: string;
    phoneNumber: string;
    accountStatus: AccountStatus;
    verificationStatus: VerificationStatus;
    registeredAt: string;
  };
  application: VerificationApplication;
  current: boolean;
  allowedActions: ('APPROVE' | 'REJECT' | 'REVOKE')[];
  applications: { id: number; status: VerificationApplication['status']; submittedAt: string }[];
  history: VerificationEvent[];
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AdminSearchParams {
  status?: Exclude<VerificationStatus, 'UNVERIFIED'>;
  q?: string;
  categoryId?: number;
  page?: number;
  size?: number;
}
