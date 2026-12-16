import { BriefcaseBusiness, Radio, UserRound } from 'lucide-react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { Badge } from '@/components/ui/badge';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { isValidVietnamesePhone } from '@/features/auth/schemas/auth-schemas';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';
import { VerificationStatusBadge } from '@/features/worker-verification/components/VerificationStatusBadge';
import { useState } from 'react';
import {
  availabilityLabel,
  workerProfileApi,
  type PrivateWorkerProfile,
} from '../api/worker-profile-api';
import { useProfileMutation } from '../api/use-profile-mutation';
import { WorkerPhoto } from './WorkerPhoto';

const verificationPath = '/worker/verification';

export function PersonalDetails({ profile }: { profile: PrivateWorkerProfile }) {
  const [draft, setDraft] = useState<string>();
  const phone = draft ?? profile.phoneNumber;
  const valid = isValidVietnamesePhone(phone);
  const update = useProfileMutation(workerProfileApi.updateContact);
  const photoId = profile.profilePhotoDocumentId;
  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-3">
          <IconTile icon={UserRound} />
          <CardTitle as="h2">Thông tin cá nhân</CardTitle>
        </div>
      </CardHeader>
      <CardContent className="grid gap-5">
        <div className="flex flex-wrap items-center gap-4">
          <WorkerPhoto
            avatar
            queryKey={verificationKeys.document('mine', photoId ?? 0)}
            alt="Ảnh hồ sơ của bạn"
            load={photoId ? () => workerVerificationApi.getMyDocument(photoId) : undefined}
          />
          <div className="min-w-0">
            <p className="text-xl font-bold break-words">{profile.fullName}</p>
            <p className="text-sm break-all text-muted-foreground">{profile.email}</p>
          </div>
        </div>
        <dl className="grid gap-3 text-sm">
          <div>
            <dt className="font-semibold">Ngày sinh</dt>
            <dd className="text-muted-foreground">
              {profile.dateOfBirth?.split('-').reverse().join('/') ?? 'Chưa cập nhật'}
            </dd>
          </div>
          <div>
            <dt className="font-semibold">Địa chỉ thường trú</dt>
            <dd className="break-words text-muted-foreground">
              {profile.residentialAddress ?? 'Chưa cập nhật'}
            </dd>
          </div>
        </dl>
        <form
          className="grid justify-items-start gap-2"
          onSubmit={(event) => {
            event.preventDefault();
            if (valid && !update.isPending)
              update.mutate(phone, { onSuccess: () => setDraft(undefined) });
          }}
        >
          <Label htmlFor="worker-phone">Số điện thoại riêng tư</Label>
          <Input
            id="worker-phone"
            autoComplete="tel"
            type="tel"
            required
            maxLength={40}
            value={phone}
            aria-invalid={!valid}
            aria-describedby={!valid ? 'worker-phone-error' : undefined}
            disabled={update.isPending}
            onChange={(event) => {
              setDraft(event.target.value);
              update.reset();
            }}
          />
          {!valid && (
            <p className="text-sm text-destructive-strong" id="worker-phone-error">
              Nhập số điện thoại di động Việt Nam hợp lệ.
            </p>
          )}
          <AccountFeedback
            error={update.error}
            message={update.isSuccess ? 'Đã lưu số điện thoại.' : undefined}
          />
          <Button
            type="submit"
            disabled={!valid || phone.trim() === profile.phoneNumber || update.isPending}
          >
            {update.isPending ? 'Đang lưu…' : 'Lưu số điện thoại'}
          </Button>
        </form>
      </CardContent>
    </Card>
  );
}

export function ProfessionalDetails({ profile }: { profile: PrivateWorkerProfile }) {
  const [draft, setDraft] = useState<string>();
  const introduction = draft ?? profile.introduction;
  const update = useProfileMutation(workerProfileApi.updateIntroduction);
  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-3">
          <IconTile icon={BriefcaseBusiness} />
          <CardTitle as="h2">Thông tin chuyên môn</CardTitle>
        </div>
        <CardDescription>
          {profile.yearsOfExperience == null
            ? 'Chưa cập nhật kinh nghiệm'
            : `${profile.yearsOfExperience} năm kinh nghiệm`}
        </CardDescription>
      </CardHeader>
      <CardContent className="grid gap-5">
        <div className="grid gap-2">
          <p className="text-sm font-semibold">Danh mục dịch vụ</p>
          <div className="flex flex-wrap gap-2">
            {profile.serviceCategories.map(({ id, name, active }) => (
              <Badge
                className="max-w-full whitespace-normal"
                key={id}
                variant={active ? 'outline' : 'muted'}
              >
                {name}
                {!active && ' (Đã ngừng hoạt động)'}
              </Badge>
            ))}
            {!profile.serviceCategories.length && (
              <p className="text-sm text-muted-foreground">Chưa có danh mục dịch vụ.</p>
            )}
          </div>
        </div>
        <form
          className="grid justify-items-start gap-2"
          onSubmit={(event) => {
            event.preventDefault();
            if (introduction.trim() && !update.isPending) {
              update.mutate(introduction.trim(), { onSuccess: () => setDraft(undefined) });
            }
          }}
        >
          <Label htmlFor="worker-intro">Giới thiệu công khai</Label>
          <Textarea
            id="worker-intro"
            value={introduction}
            required
            maxLength={2000}
            rows={5}
            aria-describedby="worker-intro-hint"
            disabled={update.isPending}
            onChange={(event) => {
              setDraft(event.target.value);
              update.reset();
            }}
          />
          <p id="worker-intro-hint" className="text-sm text-muted-foreground">
            Giới thiệu kỹ năng và dịch vụ của bạn. Tránh đưa thông tin liên hệ hoặc địa chỉ riêng
            tư.
          </p>
          <AccountFeedback
            error={update.error}
            message={update.isSuccess ? 'Đã lưu giới thiệu.' : undefined}
          />
          <Button
            type="submit"
            disabled={
              !introduction.trim() ||
              introduction.trim() === profile.introduction ||
              update.isPending
            }
          >
            {update.isPending ? 'Đang lưu…' : 'Lưu giới thiệu'}
          </Button>
        </form>
      </CardContent>
    </Card>
  );
}

export function VerificationDetails({ profile }: { profile: PrivateWorkerProfile }) {
  const pending = profile.latestApplicationStatus === 'PENDING';
  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-center gap-3">
          <CardTitle as="h2">Xác minh hồ sơ</CardTitle>
          <VerificationStatusBadge status={profile.verificationStatus} />
        </div>
        <CardDescription>
          Danh tính, ảnh hồ sơ, kinh nghiệm, chứng chỉ và danh mục dịch vụ được cập nhật sau khi
          duyệt.
        </CardDescription>
      </CardHeader>
      <CardContent className="grid justify-items-start gap-3">
        {pending && <p className="text-sm text-muted-foreground">Hồ sơ mới nhất đang chờ duyệt.</p>}
        {profile.latestApplicationStatus === 'REJECTED' && (
          <p className="text-sm text-destructive-strong">
            Hồ sơ mới nhất đã bị từ chối. Xem lý do trong hồ sơ xác minh.
          </p>
        )}
        <Link
          to={pending ? verificationPath : verificationPath + '?edit=1'}
          className={buttonVariants({ variant: 'outline' })}
        >
          {pending ? 'Xem hồ sơ đã gửi' : 'Cập nhật thông tin xác minh'}
        </Link>
      </CardContent>
    </Card>
  );
}

export function AvailabilityCard({ profile }: { profile: PrivateWorkerProfile }) {
  const update = useProfileMutation(workerProfileApi.updateAvailability);
  const available = profile.availability === 'AVAILABLE';
  const approved = profile.verificationStatus === 'APPROVED';
  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-center gap-3">
          <IconTile icon={Radio} />
          <CardTitle as="h2">Trạng thái nhận việc</CardTitle>
        </div>
        <CardDescription id="worker-availability-hint">
          {approved
            ? 'Tạm ngừng nhận cơ hội việc mới khi bạn bận. Các cam kết hiện tại vẫn tiếp tục.'
            : 'Bạn có thể bật nhận việc sau khi hồ sơ được duyệt.'}
        </CardDescription>
      </CardHeader>
      <CardContent className="grid justify-items-start gap-3">
        <Button
          role="switch"
          aria-checked={available}
          aria-label="Nhận việc"
          aria-describedby="worker-availability-hint"
          variant={available ? 'highlight' : 'outline'}
          disabled={(!approved && !available) || update.isPending}
          onClick={() => update.mutate(available ? 'UNAVAILABLE' : 'AVAILABLE')}
        >
          {update.isPending ? 'Đang cập nhật…' : availabilityLabel[profile.availability]}
        </Button>
        <AccountFeedback
          error={update.error}
          message={update.isSuccess ? 'Đã cập nhật trạng thái nhận việc.' : undefined}
        />
      </CardContent>
    </Card>
  );
}
