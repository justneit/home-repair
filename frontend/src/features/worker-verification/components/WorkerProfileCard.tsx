import { useQuery } from '@tanstack/react-query';
import {
  AlertCircle,
  Loader2,
  MapPin,
  UserRound,
  BriefcaseBusiness,
  ArrowUpRight,
} from 'lucide-react';
import { useEffect } from 'react';
import { Alert } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { authApi } from '@/features/auth/api/auth-api';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import { authStore } from '@/features/auth/session/auth-store';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';
import { BlobImage } from '@/components/BlobImage';
import { Link } from 'react-router';
import { VerificationStatusBadge } from '@/features/worker-verification/components/VerificationStatusBadge';

/** The approved worker's professional profile (an approved-only backend endpoint). */
export function WorkerProfileCard() {
  const query = useQuery({
    queryKey: verificationKeys.profile,
    queryFn: workerVerificationApi.getProfile,
    retry: false,
  });
  const verificationRequired = getApiError(query.error)?.code === 'WORKER_VERIFICATION_REQUIRED';

  // Approval was revoked since the session started: reload the account so the guard redirects.
  useEffect(() => {
    if (verificationRequired) {
      authApi
        .me()
        .then((user) => authStore.updateUser(user))
        .catch(() => {});
    }
  }, [verificationRequired]);

  const profile = query.data;
  const photoId = profile?.profilePhotoDocumentId;
  const photo = useQuery({
    queryKey: ['worker-document', 'mine', photoId],
    queryFn: () => workerVerificationApi.getMyDocument(photoId!),
    enabled: photoId != null,
    staleTime: Infinity,
  });

  return (
    <Card className="min-w-0 gap-4">
      <CardHeader>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <CardTitle as="h2" className="text-lg">
            Hồ sơ nghề nghiệp
          </CardTitle>
          <Link
            to="/worker/profile"
            className="inline-flex min-h-10 items-center gap-1 rounded-lg text-sm font-semibold text-primary hover:underline"
          >
            Xem hồ sơ <ArrowUpRight aria-hidden="true" className="size-4" />
          </Link>
        </div>
      </CardHeader>
      <CardContent>
        {query.isPending && (
          <p className="flex items-center gap-2 text-sm text-muted-foreground" role="status">
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
            Đang tải hồ sơ...
          </p>
        )}
        {query.isError && (
          <Alert variant="destructive" role="alert">
            <AlertCircle aria-hidden="true" />
            <p>{getErrorMessage(query.error)}</p>
          </Alert>
        )}
        {profile && (
          <div className="grid gap-4 text-sm">
            <div className="flex items-center gap-3">
              <div className="grid size-14 shrink-0 place-items-center overflow-hidden rounded-full bg-secondary">
                {photo.data ? (
                  <BlobImage
                    blob={photo.data}
                    alt={profile.fullName}
                    className="size-full object-cover"
                  />
                ) : (
                  <UserRound aria-hidden="true" />
                )}
              </div>
              <div className="grid justify-items-start gap-1">
                <p className="text-base font-bold wrap-anywhere">{profile.fullName}</p>
                <VerificationStatusBadge status={profile.verificationStatus} />
              </div>
            </div>
            <div className="grid gap-2">
              <p className="flex items-center gap-2">
                <BriefcaseBusiness className="size-4 shrink-0" aria-hidden="true" />
                {profile.yearsOfExperience} năm kinh nghiệm
              </p>
              <p className="flex items-start gap-2">
                <MapPin className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                <span className="line-clamp-2 wrap-anywhere">
                  {profile.serviceAreas.join(', ') || 'Chưa cập nhật khu vực'}
                </span>
              </p>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {profile.serviceCategories.map((category) => (
                <Badge key={category.id} variant="outline">
                  {category.name}
                </Badge>
              ))}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
