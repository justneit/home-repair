import { useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/services/api-client';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';

export const labels = {
  PUNCTUALITY: 'Đúng giờ',
  WORKMANSHIP: 'Tay nghề tốt',
  PROFESSIONALISM: 'Chuyên nghiệp',
  PRICING: 'Giá hợp lý',
  CLEANLINESS: 'Gọn gàng',
  COMMUNICATION: 'Giao tiếp tốt',
};
export type Tag = keyof typeof labels;
export type Scope = 'customer' | 'worker' | 'admin' | 'public';
export type Score = { average: number | null; count: number };
export type Summary = {
  score: Score;
  distribution: Record<number, number>;
  completed: number;
  completionRate: number | null;
  positiveTags: Tag[];
};
export type WorkerCard = { id: number; name: string; years: number; score: Score };
export type Target = 'REVIEW' | 'RESPONSE';
export type Review = {
  id: number;
  revision: number;
  workerId: number;
  workerName: string;
  author: string;
  rating: number;
  feedback: string;
  tags: Tag[];
  photos: number[];
  created: string;
  response: string | null;
  hidden: boolean;
  responseHidden: boolean;
  booking: number | null;
  editable: boolean;
  history: {
    target: Target;
    action: string;
    reason: string;
    at: string;
    actor: number;
    open: boolean;
    content: string | null;
  }[];
};
export type Page = { summary: Summary | null; items: Review[]; more: boolean };
export const bookingPath = (id: number) => '/v1/customer/bookings/' + id + '/review';
export const read = async <T>(url: string, params?: object) =>
  (await apiClient.get<T>(url, { params })).data;
export function useReviewAction() {
  const client = useQueryClient();
  return useMutation({
    mutationFn: async ({
      url,
      method = 'post',
      data,
    }: {
      url: string;
      method?: 'post' | 'put' | 'delete';
      data?: unknown;
    }) => {
      await apiClient.request({
        url,
        method,
        data,
        headers: data instanceof FormData ? { 'Content-Type': 'multipart/form-data' } : undefined,
      });
    },
    onSuccess: () => client.invalidateQueries({ queryKey: ['reviews'] }),
  });
}
export function message(error: unknown) {
  const code = getApiError(error)?.code;
  if (code === 'REVIEW_CONFLICT')
    return 'Nội dung đã thay đổi, đã được gửi hoặc quá hạn. Vui lòng tải lại trang.';
  if (code === 'VALIDATION_ERROR')
    return 'Kiểm tra nội dung và ảnh. Không chia sẻ số điện thoại hoặc email.';
  return getErrorMessage(error);
}
