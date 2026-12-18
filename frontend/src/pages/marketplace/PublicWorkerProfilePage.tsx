import { Reviews } from '@/features/reviews/Reviews';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, BriefcaseBusiness, Images, MapPin } from 'lucide-react';
import { Link, useParams } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { Badge } from '@/components/ui/badge';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { getApiError } from '@/features/auth/lib/error-messages';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import {
  availabilityLabel,
  profileKeys,
  workerProfileApi,
} from '@/features/worker-profile/api/worker-profile-api';
import { portfolioNotice } from '@/features/worker-profile/components/PortfolioCard';
import { WorkerPhoto } from '@/features/worker-profile/components/WorkerPhoto';
import { VerificationStatusBadge } from '@/features/worker-verification/components/VerificationStatusBadge';

export function PublicWorkerProfilePage() {
  const { id = '' } = useParams();
  const validId = /^[1-9][0-9]{0,18}$/u.test(id) && BigInt(id) <= 9_223_372_036_854_775_807n;
  const key = profileKeys.public(id);
  const query = useQuery({
    queryKey: key,
    queryFn: () => workerProfileApi.public(id),
    enabled: validId,
    retry: false,
  });
  const unavailable = !validId || getApiError(query.error)?.code === 'NOT_FOUND';
  const profile = !query.isError && query.data;
  return (
    <div className="mx-auto grid max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <Link
        to="/services"
        className={buttonVariants({ variant: 'ghost', className: 'justify-self-start' })}
      >
        <ArrowLeft aria-hidden="true" />
        Xem danh mục dịch vụ
      </Link>
      {profile ? (
        <>
          <Card>
            <CardContent className="flex flex-wrap items-center gap-6">
              <WorkerPhoto
                avatar
                alt={`Ảnh hồ sơ của ${profile.displayName}`}
                queryKey={[...key, 'photo']}
                load={profile.hasProfilePhoto ? () => workerProfileApi.publicPhoto(id) : undefined}
              />
              <div className="grid min-w-0 gap-3">
                <PageHeader
                  title={<span className="break-words">{profile.displayName}</span>}
                  description={`${profile.yearsOfExperience} năm kinh nghiệm`}
                />
                <div className="flex flex-wrap gap-2">
                  <VerificationStatusBadge status={profile.verificationStatus} />
                  <Badge variant={profile.availability === 'AVAILABLE' ? 'success' : 'muted'}>
                    {availabilityLabel[profile.availability]}
                  </Badge>
                </div>
              </div>
            </CardContent>
          </Card>
          <div className="grid items-start gap-6 lg:grid-cols-[3fr_2fr]">
            <Card>
              <CardHeader>
                <div className="flex items-center gap-3">
                  <IconTile icon={BriefcaseBusiness} />
                  <CardTitle as="h2">Chuyên môn và dịch vụ</CardTitle>
                </div>
              </CardHeader>
              <CardContent className="grid gap-4">
                <p className="break-words whitespace-pre-line">
                  {profile.introduction || 'Chưa có giới thiệu.'}
                </p>
                {profile.serviceCategories.length ? (
                  <ul className="flex flex-wrap gap-2" aria-label="Danh mục dịch vụ đã duyệt">
                    {profile.serviceCategories.map((category) => (
                      <li key={category.id}>
                        <Badge variant="outline" className="max-w-full whitespace-normal">
                          {category.name}
                        </Badge>
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="text-sm text-muted-foreground">
                    Chưa có danh mục dịch vụ đang hoạt động.
                  </p>
                )}
              </CardContent>
            </Card>
            <Card>
              <CardHeader>
                <div className="flex items-center gap-3">
                  <IconTile icon={MapPin} />
                  <CardTitle as="h2">Khu vực phục vụ</CardTitle>
                </div>
              </CardHeader>
              <CardContent>
                {profile.serviceAreas.length ? (
                  <ul className="grid gap-2 text-sm">
                    {profile.serviceAreas.map((name) => (
                      <li key={name}>{name}</li>
                    ))}
                  </ul>
                ) : (
                  <p className="text-sm text-muted-foreground">Chưa công bố khu vực phục vụ.</p>
                )}
              </CardContent>
            </Card>
          </div>
          <Card>
            <CardHeader>
              <div className="flex items-center gap-3">
                <IconTile icon={Images} />
                <CardTitle as="h2">Ảnh công việc</CardTitle>
              </div>
              <CardDescription>{portfolioNotice}</CardDescription>
            </CardHeader>
            <CardContent>
              {profile.portfolio.length ? (
                <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                  {profile.portfolio.map((item) => (
                    <li key={item.id} className="grid content-start gap-2">
                      <WorkerPhoto
                        queryKey={[...key, 'portfolio', item.id]}
                        alt={item.title || 'Ảnh công việc đã hoàn thành'}
                        load={() => workerProfileApi.publicPhoto(id, item.id)}
                      />
                      {item.title && <h3 className="font-semibold break-words">{item.title}</h3>}
                      {item.description && (
                        <p className="text-sm break-words whitespace-pre-line text-muted-foreground">
                          {item.description}
                        </p>
                      )}
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="text-sm text-muted-foreground">Chưa có ảnh công việc.</p>
              )}
            </CardContent>
          </Card>
          <Reviews scope="public" profile={id} />
        </>
      ) : (
        <>
          <PageHeader title="Hồ sơ thợ sửa chữa" />
          {unavailable ? (
            <p role="status" className="text-muted-foreground">
              Hồ sơ này hiện không công khai hoặc không tồn tại.
            </p>
          ) : query.isPending ? (
            <AccountLoading>Đang tải hồ sơ thợ…</AccountLoading>
          ) : (
            <AccountFeedback error={query.error} retry={() => query.refetch()} />
          )}
        </>
      )}
    </div>
  );
}
