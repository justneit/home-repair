import { Badge } from '@/components/ui/badge';
import {
  ProtectedDocument,
  type DocumentLoader,
} from '@/features/worker-verification/components/ProtectedDocument';
import { formatDate, formatDateTime } from '@/features/worker-verification/lib/labels';
import type { VerificationApplication } from '@/features/worker-verification/types/verification';

/** Read-only view of a submitted application, including its documents. */
export function ApplicationDetails({
  application,
  loader,
}: {
  application: VerificationApplication;
  loader: DocumentLoader;
}) {
  return (
    <div className="grid gap-6">
      <section aria-labelledby="personal-heading" className="grid gap-3">
        <h3 id="personal-heading" className="font-semibold">
          Thông tin cá nhân
        </h3>
        <dl className="grid gap-4 text-sm sm:grid-cols-2 lg:grid-cols-3">
          <Item label="Họ và tên" value={application.fullName} />
          <Item label="Ngày sinh" value={formatDate(application.dateOfBirth)} />
          <Item label="Ngày gửi" value={formatDateTime(application.submittedAt)} />
          <Item label="Địa chỉ thường trú" value={application.residentialAddress} wide />
        </dl>
      </section>

      <section aria-labelledby="professional-heading" className="grid gap-3">
        <h3 id="professional-heading" className="font-semibold">
          Thông tin chuyên môn
        </h3>
        <dl className="grid gap-4 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-muted-foreground">Danh mục dịch vụ</dt>
            <dd className="mt-1 flex flex-wrap gap-1.5">
              {application.serviceCategories.map((category) => (
                <Badge key={category.id} variant="outline">
                  {category.name}
                  {!category.active && ' (ngừng hoạt động)'}
                </Badge>
              ))}
            </dd>
          </div>
          <Item label="Kinh nghiệm" value={`${application.yearsOfExperience} năm`} />
          <Item label="Khu vực phục vụ" value={application.serviceAreas.join(', ')} wide />
          <Item label="Giới thiệu" value={application.introduction} wide />
        </dl>
      </section>

      <section aria-labelledby="documents-heading" className="grid gap-3">
        <h3 id="documents-heading" className="font-semibold">
          Giấy tờ đã gửi
        </h3>
        <div className="grid grid-cols-2 gap-4 md:grid-cols-3 xl:grid-cols-4">
          {application.documents.map((document) => (
            <ProtectedDocument key={document.id} document={document} loader={loader} />
          ))}
        </div>
      </section>
    </div>
  );
}

function Item({ label, value, wide }: { label: string; value: string; wide?: boolean }) {
  return (
    <div className={wide ? 'min-w-0 sm:col-span-2 lg:col-span-3' : 'min-w-0'}>
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-medium break-words whitespace-pre-line">{value}</dd>
    </div>
  );
}
