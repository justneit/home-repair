import { useQuery } from '@tanstack/react-query';
import { AlertCircle, Loader2 } from 'lucide-react';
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
import { ProtectedDocument } from '@/features/worker-verification/components/ProtectedDocument';
import { VerificationStatusBadge } from '@/features/worker-verification/components/VerificationStatusBadge';
import { formatDateTime } from '@/features/worker-verification/lib/labels';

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

  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-center gap-3">
          <CardTitle as="h2" className="text-xl">
            Hồ sơ nghề nghiệp
          </CardTitle>
          {query.data && <VerificationStatusBadge status={query.data.verificationStatus} />}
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
        {query.data && (
          <div className="grid gap-6 sm:grid-cols-[10rem_1fr]">
            {query.data.profilePhotoDocumentId !== null && (
              <ProtectedDocument
                document={{
                  id: query.data.profilePhotoDocumentId,
                  type: 'PROFILE_PHOTO',
                  contentType: 'image/*',
                  sizeBytes: 0,
                  originalFilename: '',
                }}
                loader={{ scope: 'mine', load: workerVerificationApi.getMyDocument }}
              />
            )}
            <dl className="grid content-start gap-4 text-sm">
              <div>
                <dt className="text-muted-foreground">Danh mục dịch vụ</dt>
                <dd className="mt-1 flex flex-wrap gap-1.5">
                  {query.data.serviceCategories.map((category) => (
                    <Badge key={category.id} variant="outline">
                      {category.name}
                    </Badge>
                  ))}
                </dd>
              </div>
              <div>
                <dt className="text-muted-foreground">Kinh nghiệm · Khu vực</dt>
                <dd className="font-medium">
                  {query.data.yearsOfExperience} năm · {query.data.serviceAreas.join(', ')}
                </dd>
              </div>
              <div>
                <dt className="text-muted-foreground">Giới thiệu</dt>
                <dd className="break-words whitespace-pre-line">{query.data.introduction}</dd>
              </div>
              <div>
                <dt className="text-muted-foreground">Được duyệt lúc</dt>
                <dd>{formatDateTime(query.data.approvedAt)}</dd>
              </div>
            </dl>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
