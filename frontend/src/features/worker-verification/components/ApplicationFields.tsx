import { Controller, useFormContext, useWatch } from 'react-hook-form';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { FormField } from '@/features/auth/components/FormField';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { FacePhotoField } from '@/features/worker-verification/components/FacePhotoField';
import { CertificatesField, FileField } from '@/features/worker-verification/components/FileField';
import { ServiceAreasInput } from '@/features/worker-verification/components/ServiceAreasInput';
import { ServiceCategoryPicker } from '@/features/worker-verification/components/ServiceCategoryPicker';
import { useFacePhotoRequired } from '@/features/worker-verification/hooks/useFacePhotoRequired';
import { DOCUMENT_LABEL } from '@/features/worker-verification/lib/labels';
import {
  CERTIFICATE_TYPES,
  MAX_CERTIFICATES,
  MIN_AGE,
  type ApplicationInput,
} from '@/features/worker-verification/schemas/worker-schemas';
import type { DocumentType } from '@/features/worker-verification/types/verification';

/** Step 2: categories, experience, introduction, service areas. */
export function ProfessionalFields({ verificationOnly = false }: { verificationOnly?: boolean }) {
  const {
    register,
    control,
    formState: { errors },
  } = useFormContext<ApplicationInput>();
  const introduction = useWatch({ control, name: 'introduction' }) ?? '';

  return (
    <div className="grid gap-6">
      <Controller
        name="serviceCategoryIds"
        control={control}
        render={({ field }) => (
          <ServiceCategoryPicker
            value={field.value}
            onChange={field.onChange}
            error={errors.serviceCategoryIds?.message}
          />
        )}
      />

      <FormField
        id="yearsOfExperience"
        label="Số năm kinh nghiệm"
        error={errors.yearsOfExperience?.message}
      >
        <Input
          {...fieldA11y('yearsOfExperience', errors.yearsOfExperience?.message)}
          type="number"
          inputMode="numeric"
          min={0}
          max={60}
          className="sm:max-w-40"
          {...register('yearsOfExperience')}
        />
      </FormField>

      {!verificationOnly && (
        <>
          <FormField
            id="introduction"
            label="Giới thiệu chuyên môn"
            error={errors.introduction?.message}
          >
            <Textarea
              {...fieldA11y('introduction', errors.introduction?.message)}
              rows={5}
              maxLength={2000}
              placeholder="Kinh nghiệm, công việc tiêu biểu, thế mạnh của bạn..."
              {...register('introduction')}
            />
            <p className="text-right text-xs text-muted-foreground">
              {introduction.trim().length}/2000 ký tự (tối thiểu 30)
            </p>
          </FormField>

          <Controller
            name="serviceAreas"
            control={control}
            render={({ field }) => (
              <ServiceAreasInput
                value={field.value}
                onChange={field.onChange}
                error={errors.serviceAreas?.message ?? errors.serviceAreas?.[0]?.message}
              />
            )}
          />
        </>
      )}
    </div>
  );
}

const IMAGE_PARTS = [
  {
    name: 'profilePhoto',
    type: 'PROFILE_PHOTO',
    description: 'Ảnh rõ mặt, dùng làm ảnh hồ sơ của bạn.',
  },
  {
    name: 'idCardFront',
    type: 'ID_CARD_FRONT',
    description:
      'Chụp thẻ thật, đủ 4 góc, rõ chữ, không lóa. Không dùng bản photo hay ảnh màn hình.',
    cameraFileName: 'cccd-mat-truoc.jpg',
  },
  {
    name: 'idCardBack',
    type: 'ID_CARD_BACK',
    description: 'Chụp thẻ thật, đủ 4 góc, rõ chữ, không lóa.',
    cameraFileName: 'cccd-mat-sau.jpg',
  },
  {
    name: 'portrait',
    type: 'PORTRAIT',
    description: 'Ảnh chụp chính diện, không đeo kính râm hay khẩu trang.',
  },
] as const satisfies readonly {
  name: keyof ApplicationInput;
  type: DocumentType;
  description: string;
  cameraFileName?: string;
}[];

function maxBirthDate(): string {
  const date = new Date();
  date.setFullYear(date.getFullYear() - MIN_AGE);
  return date.toISOString().slice(0, 10);
}

/**
 * Step 3: date of birth, address and documents. `keptDocuments` names the files of the previous
 * application that are kept when no new file is chosen (resubmission only).
 */
export function IdentityFields({
  keptDocuments,
  keptCertificateCount = 0,
}: {
  keptDocuments?: Partial<Record<DocumentType, string>>;
  keptCertificateCount?: number;
}) {
  const {
    register,
    control,
    formState: { errors },
  } = useFormContext<ApplicationInput>();
  const facePhotoRequired = useFacePhotoRequired();
  // The face photo taken by camera replaces the portrait.
  const imageParts = IMAGE_PARTS.filter(
    (part) => part.name !== 'portrait' || !facePhotoRequired || errors.portrait,
  );

  return (
    <div className="grid gap-6">
      <div className="grid gap-5 sm:grid-cols-[minmax(0,14rem)_1fr]">
        <FormField id="dateOfBirth" label="Ngày sinh" error={errors.dateOfBirth?.message}>
          <Input
            {...fieldA11y('dateOfBirth', errors.dateOfBirth?.message)}
            type="date"
            max={maxBirthDate()}
            {...register('dateOfBirth')}
          />
        </FormField>
        <FormField
          id="residentialAddress"
          label="Địa chỉ thường trú"
          error={errors.residentialAddress?.message}
        >
          <Input
            {...fieldA11y('residentialAddress', errors.residentialAddress?.message)}
            autoComplete="street-address"
            placeholder="Số nhà, đường, phường/xã, quận/huyện, tỉnh/thành phố"
            maxLength={255}
            {...register('residentialAddress')}
          />
        </FormField>
      </div>

      <div className="grid gap-5 md:grid-cols-2">
        {imageParts.map((part) => (
          <Controller
            key={part.name}
            name={part.name}
            control={control}
            render={({ field }) => (
              <FileField
                id={part.name}
                label={DOCUMENT_LABEL[part.type]}
                description={part.description}
                value={field.value}
                onChange={field.onChange}
                cameraFileName={'cameraFileName' in part ? part.cameraFileName : undefined}
                error={errors[part.name]?.message}
                emptyContent={
                  keptDocuments?.[part.type] ? (
                    <p className="text-muted-foreground">
                      Giữ ảnh đã gửi trước đó
                      <span className="block truncate text-xs">{keptDocuments[part.type]}</span>
                    </p>
                  ) : undefined
                }
              />
            )}
          />
        ))}
      </div>

      {(facePhotoRequired || errors.facePhoto) && (
        <Controller
          name="facePhoto"
          control={control}
          render={({ field }) => (
            <FacePhotoField
              value={field.value}
              onChange={field.onChange}
              error={errors.facePhoto?.message}
              kept={Boolean(keptDocuments?.FACE_PHOTO)}
            />
          )}
        />
      )}

      <Controller
        name="certificates"
        control={control}
        render={({ field }) => (
          <CertificatesField
            id="certificates"
            value={field.value}
            onChange={field.onChange}
            error={errors.certificates?.message}
            accept={CERTIFICATE_TYPES.join(',')}
            max={MAX_CERTIFICATES}
            emptyContent={
              keptCertificateCount > 0 ? (
                <p className="text-sm text-muted-foreground">
                  Giữ {keptCertificateCount} chứng chỉ đã gửi trước đó. Thêm tệp mới để thay thế.
                </p>
              ) : undefined
            }
          />
        )}
      />
    </div>
  );
}

/** Consent checkbox required before identity documents are processed. */
export function ConsentField() {
  const {
    register,
    formState: { errors },
  } = useFormContext<ApplicationInput>();
  const error = errors.identityDocumentConsent?.message;
  const facePhotoRequired = useFacePhotoRequired();

  return (
    <div className="grid gap-2">
      <label className="flex cursor-pointer items-start gap-3 rounded-xl border bg-card p-4 text-sm has-checked:border-primary has-checked:bg-highlight/20 has-focus-visible:ring-[3px] has-focus-visible:ring-ring/40">
        <input
          type="checkbox"
          className="mt-0.5 size-4 shrink-0 accent-primary"
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? 'identityDocumentConsent-error' : undefined}
          {...register('identityDocumentConsent')}
        />
        <span>
          Tôi đồng ý cho Homivo xử lý ảnh CCCD{!facePhotoRequired && ', ảnh chân dung'} và thông tin
          cá nhân của tôi chỉ để xác minh danh tính thợ. Giấy tờ được lưu trữ riêng tư, chỉ tôi và
          quản trị viên được xem trên Homivo.
          {facePhotoRequired &&
            ' Tôi cũng đồng ý cho Homivo xử lý ảnh chụp trực tiếp và dữ liệu khuôn mặt của tôi, và gửi ảnh CCCD cùng ảnh khuôn mặt này cho VNPT eKYC để đọc và kiểm tra giấy tờ, kiểm tra người thật và so khớp khuôn mặt.'}
        </span>
      </label>
      {error && (
        <p id="identityDocumentConsent-error" className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  );
}
