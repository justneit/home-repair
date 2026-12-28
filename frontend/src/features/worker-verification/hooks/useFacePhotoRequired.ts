import { useQuery } from '@tanstack/react-query';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';

/**
 * Whether the server runs automated identity checks and therefore needs a face photo. If this
 * cannot be loaded, the server still refuses an application without the photo.
 */
export function useFacePhotoRequired(): boolean {
  const { data } = useQuery({
    queryKey: verificationKeys.requirements,
    queryFn: workerVerificationApi.getRequirements,
    staleTime: 5 * 60_000,
  });
  return data?.facePhotoRequired ?? false;
}
