import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router';
import { getApiError } from '@/features/auth/lib/error-messages';
import {
  serviceRequestKeys,
  serviceRequestsApi,
} from '@/features/service-requests/api/service-requests-api';

/** The request named by the `:id` route parameter. */
export function useServiceRequest() {
  const id = Number(useParams().id);
  const query = useQuery({
    queryKey: serviceRequestKeys.detail(id),
    queryFn: () => serviceRequestsApi.get(id),
    refetchInterval: (query) => (query.state.data?.status === 'OPEN' ? 60000 : false),
    enabled: Number.isSafeInteger(id) && id > 0,
  });
  const notFound =
    !(Number.isSafeInteger(id) && id > 0) || getApiError(query.error)?.code === 'NOT_FOUND';
  return { query, notFound };
}
