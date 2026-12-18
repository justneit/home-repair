import { apiClient } from '@/services/api-client';

export type Side = 'customer' | 'worker';

export interface DisputeSummary {
  id: number;
  bookingId: number;
  requestId: number;
  title: string;
  category: string;
  status: string;
  openedByRole: string;
  openedByMe: boolean;
  outcome: string | null;
  evidenceDueAt: string | null;
  evidenceRequestedFromMe: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface DisputeEntry {
  id: number;
  authorRole: string;
  mine: boolean;
  kind: string;
  body: string | null;
  fromStatus: string | null;
  toStatus: string | null;
  createdAt: string;
  attachments: { id: number; entryId: number; contentType: string; sizeBytes: number }[];
}

export interface DisputeView {
  summary: DisputeSummary;
  myRole: string;
  description: string;
  desiredOutcome: string | null;
  serviceSuspended: boolean;
  paymentHeld: boolean;
  resolutionSummary: string | null;
  revision: number;
  canAddStatement: boolean;
  canWithdraw: boolean;
  entries: DisputeEntry[];
}

export interface Eligibility {
  bookingId: number;
  bookingStatus: string;
  categories: string[];
  activeCategories: string[];
  canSuspendService: boolean;
  filingDeadline: string | null;
  open: boolean;
}

export interface DisputePage {
  items: DisputeSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export const disputeKeys = {
  all: ['disputes'] as const,
  list: (side: Side, status: string, page: number) =>
    ['disputes', side, 'list', status, page] as const,
  detail: (side: Side, id: number) => ['disputes', side, id] as const,
  eligibility: (side: Side, bookingId: number) =>
    ['disputes', side, 'eligibility', bookingId] as const,
};

const base = (side: Side) => `/v1/${side}/disputes`;

function multipart(partName: string, json: object, files: File[]) {
  const form = new FormData();
  form.append(partName, new Blob([JSON.stringify(json)], { type: 'application/json' }));
  files.forEach((file) => form.append('files', file));
  return form;
}

export const disputesApi = {
  list: async (side: Side, status: string, page: number) =>
    (
      await apiClient.get<DisputePage>(base(side), {
        params: { status: status || undefined, page },
      })
    ).data,
  get: async (side: Side, id: number) =>
    (await apiClient.get<DisputeView>(`${base(side)}/${id}`)).data,
  eligibility: async (side: Side, bookingId: number) =>
    (await apiClient.get<Eligibility>(`${base(side)}/eligibility`, { params: { bookingId } })).data,
  open: async (
    side: Side,
    body: {
      bookingId: number;
      category: string;
      description: string;
      desiredOutcome?: string;
      suspendService: boolean;
    },
    files: File[],
  ) => (await apiClient.post<DisputeView>(base(side), multipart('case', body, files))).data,
  statement: async (side: Side, id: number, body: string, files: File[]) =>
    (
      await apiClient.post<DisputeView>(
        `${base(side)}/${id}/statements`,
        multipart('statement', { body }, files),
      )
    ).data,
  withdraw: async (side: Side, id: number, reason: string, revision: number) =>
    (await apiClient.post<DisputeView>(`${base(side)}/${id}/withdraw`, { reason, revision })).data,
  file: (side: Side, id: number, attachment: number) =>
    `${base(side)}/${id}/attachments/${attachment}`,
};
