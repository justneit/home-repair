import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery } from '@tanstack/react-query';
import { AlertCircle, Loader2, Send } from 'lucide-react';
import { useMemo } from 'react';
import { FormProvider, useForm } from 'react-hook-form';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { FormField } from '@/features/auth/components/FormField';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import {
  serviceCategoriesApi,
  serviceCategoryKeys,
} from '@/features/service-categories/api/service-categories-api';
import { workerVerificationApi } from '@/features/worker-verification/api/worker-verification-api';
import {
  ConsentField,
  IdentityFields,
  ProfessionalFields,
} from '@/features/worker-verification/components/ApplicationFields';
import { useFacePhotoRequired } from '@/features/worker-verification/hooks/useFacePhotoRequired';
import {
  applicationSchema,
  backendFieldMessage,
  type ApplicationInput,
  type ApplicationValues,
} from '@/features/worker-verification/schemas/worker-schemas';
import type {
  DocumentType,
  VerificationApplication,
  WorkerVerificationOverview,
} from '@/features/worker-verification/types/verification';

/**
 * Submits a new application: the first one of a worker registered before verification existed,
 * or a correction after rejection/revocation. Prefilled from the previous application; files that
 * are not replaced are kept by the backend.
 */
export function ResubmitApplicationForm({
  fullName,
  previous,
  revision = false,
  onSubmitted,
  onCancel,
}: {
  fullName: string;
  previous: VerificationApplication | null;
  revision?: boolean;
  onSubmitted: (overview: WorkerVerificationOverview) => void;
  onCancel?: () => void;
}) {
  const { data: activeCategories } = useQuery({
    queryKey: serviceCategoryKeys.active,
    queryFn: serviceCategoriesApi.listActive,
    staleTime: 5 * 60_000,
  });
  const facePhotoRequired = useFacePhotoRequired();
  const hasFacePhoto = previous?.documents.some((document) => document.type === 'FACE_PHOTO');
  const hasPortrait = previous?.documents.some((document) => document.type === 'PORTRAIT');
  const schema = useMemo(
    () =>
      applicationSchema(
        previous === null,
        facePhotoRequired && !hasFacePhoto,
        !facePhotoRequired && !hasPortrait,
      ),
    [previous, facePhotoRequired, hasFacePhoto, hasPortrait],
  );

  const methods = useForm<ApplicationInput, unknown, ApplicationValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      fullName: previous?.fullName ?? fullName,
      // Categories deactivated since the last submission can no longer be chosen.
      serviceCategoryIds: (previous?.serviceCategories ?? [])
        .filter((category) => category.active)
        .map((category) => category.id),
      yearsOfExperience: previous ? String(previous.yearsOfExperience) : '',
      introduction: previous?.introduction ?? '',
      serviceAreas: previous?.serviceAreas ?? [],
      dateOfBirth: previous?.dateOfBirth ?? '',
      residentialAddress: previous?.residentialAddress ?? '',
      profilePhoto: null,
      idCardFront: null,
      idCardBack: null,
      portrait: null,
      facePhoto: null,
      certificates: [],
      identityDocumentConsent: false,
    },
  });

  const keptDocuments: Partial<Record<DocumentType, string>> = {};
  for (const document of previous?.documents ?? []) {
    if (document.type !== 'CERTIFICATE') keptDocuments[document.type] = document.originalFilename;
  }
  const keptCertificateCount =
    previous?.documents.filter((document) => document.type === 'CERTIFICATE').length ?? 0;

  const mutation = useMutation({
    mutationFn: (values: ApplicationValues) =>
      workerVerificationApi.submit(
        {
          fullName: values.fullName,
          serviceCategoryIds: values.serviceCategoryIds,
          yearsOfExperience: Number(values.yearsOfExperience),
          introduction: values.introduction,
          serviceAreas: values.serviceAreas,
          dateOfBirth: values.dateOfBirth,
          residentialAddress: values.residentialAddress,
          identityDocumentConsent: values.identityDocumentConsent,
        },
        {
          profilePhoto: values.profilePhoto,
          idCardFront: values.idCardFront,
          idCardBack: values.idCardBack,
          portrait: facePhotoRequired ? null : values.portrait,
          facePhoto: values.facePhoto,
          certificates: values.certificates,
        },
      ),
    onSuccess: onSubmitted,
    onError: (error) => {
      for (const key of Object.keys(getApiError(error)?.fieldErrors ?? {})) {
        const name = key.replace(/\[\d+\]$/, '') as keyof ApplicationInput;
        methods.setError(name, { message: backendFieldMessage(key) });
      }
    },
  });

  const onSubmit = methods.handleSubmit((values) => {
    if (!mutation.isPending) mutation.mutate(values);
  });

  const errors = methods.formState.errors;
  const removedCategories =
    activeCategories && previous
      ? previous.serviceCategories.filter((category) => !category.active)
      : [];

  return (
    <FormProvider {...methods}>
      <form noValidate onSubmit={onSubmit} className="grid gap-8">
        {mutation.isError && (
          <Alert variant="destructive" role="alert">
            <AlertCircle aria-hidden="true" />
            <p>{getErrorMessage(mutation.error)}</p>
          </Alert>
        )}

        <section className="grid gap-5" aria-labelledby="resubmit-personal">
          <h3 id="resubmit-personal" className="text-base font-semibold">
            Thông tin cá nhân
          </h3>
          <FormField
            id="fullName"
            label="Họ và tên (như trên CCCD)"
            error={errors.fullName?.message}
          >
            <Input
              {...fieldA11y('fullName', errors.fullName?.message)}
              autoComplete="name"
              {...methods.register('fullName')}
            />
          </FormField>
        </section>

        <section className="grid gap-5" aria-labelledby="resubmit-professional">
          <h3 id="resubmit-professional" className="text-base font-semibold">
            Thông tin chuyên môn
          </h3>
          {removedCategories.length > 0 && (
            <p className="text-sm text-muted-foreground">
              Danh mục đã ngừng hoạt động và được bỏ chọn:{' '}
              {removedCategories.map((category) => category.name).join(', ')}.
            </p>
          )}
          <ProfessionalFields verificationOnly={revision} />
        </section>

        <section className="grid gap-5" aria-labelledby="resubmit-identity">
          <h3 id="resubmit-identity" className="text-base font-semibold">
            Xác minh danh tính
          </h3>
          {previous && (
            <p className="text-sm text-muted-foreground">
              Chỉ cần tải lên những ảnh muốn thay đổi; ảnh không thay sẽ giữ nguyên như lần gửi
              trước.
            </p>
          )}
          <IdentityFields
            keptDocuments={keptDocuments}
            keptCertificateCount={keptCertificateCount}
          />
        </section>

        <ConsentField />

        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          {onCancel && (
            <Button
              type="button"
              variant="outline"
              onClick={onCancel}
              disabled={mutation.isPending}
            >
              Hủy
            </Button>
          )}
          <Button type="submit" size="lg" disabled={mutation.isPending}>
            {mutation.isPending ? (
              <Loader2 className="animate-spin" aria-hidden="true" />
            ) : (
              <Send aria-hidden="true" />
            )}
            {mutation.isPending ? 'Đang gửi hồ sơ...' : 'Gửi hồ sơ xác minh'}
          </Button>
        </div>
      </form>
    </FormProvider>
  );
}
