import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery } from '@tanstack/react-query';
import {
  AlertCircle,
  ArrowLeft,
  ArrowRight,
  Check,
  CheckCircle2,
  Loader2,
  Pencil,
} from 'lucide-react';
import { useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { FormProvider, useForm, useFormContext, type FieldErrors } from 'react-hook-form';
import { useNavigate } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { authApi } from '@/features/auth/api/auth-api';
import { EmailCodeVerification } from '@/features/auth/components/EmailCodeVerification';
import { FormField } from '@/features/auth/components/FormField';
import type { LoginLocationState } from '@/features/auth/components/LoginForm';
import { PasswordInput } from '@/features/auth/components/PasswordInput';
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
import { DOCUMENT_LABEL, formatDate } from '@/features/worker-verification/lib/labels';
import {
  backendFieldMessage,
  WIZARD_STEP_FIELDS,
  workerRegistrationSchema,
  type WorkerRegistrationInput,
  type WorkerRegistrationValues,
} from '@/features/worker-verification/schemas/worker-schemas';
import type { EmailCodeSent } from '@/features/auth/types/auth';
import { cn } from '@/lib/utils';

const STEPS = [
  { title: 'Tài khoản', description: 'Thông tin đăng nhập và liên hệ.' },
  { title: 'Chuyên môn', description: 'Dịch vụ bạn cung cấp và khu vực phục vụ.' },
  { title: 'Xác minh danh tính', description: 'Ngày sinh, địa chỉ và giấy tờ tùy thân.' },
  { title: 'Xem lại và gửi', description: 'Kiểm tra thông tin trước khi gửi hồ sơ.' },
];

type FieldName = keyof WorkerRegistrationInput;

function stepOf(field: string): number {
  const name = field.replace(/\[\d+\]$/, '');
  const index = WIZARD_STEP_FIELDS.findIndex((fields) =>
    (fields as readonly string[]).includes(name),
  );
  return index === -1 ? 0 : index;
}

const normalizeEmail = (email: string) => email.trim().toLowerCase();

/**
 * Worker registration in four steps. The email is verified with a code at the end of step 1;
 * nothing else is sent until the last step, where the backend creates the account, profile and
 * application together (or nothing at all).
 */
export function WorkerRegistrationWizard() {
  const navigate = useNavigate();
  const [step, setStep] = useState(0);
  const [codeSent, setCodeSent] = useState<EmailCodeSent | null>(null);
  const [verified, setVerified] = useState<{ email: string; token: string } | null>(null);
  const headingRef = useRef<HTMLHeadingElement>(null);
  const previousStep = useRef(step);

  const facePhotoRequired = useFacePhotoRequired();
  const schema = useMemo(() => workerRegistrationSchema(facePhotoRequired), [facePhotoRequired]);

  const methods = useForm<WorkerRegistrationInput, unknown, WorkerRegistrationValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      fullName: '',
      email: '',
      phoneNumber: '',
      password: '',
      confirmPassword: '',
      serviceCategoryIds: [],
      yearsOfExperience: '',
      introduction: '',
      serviceAreas: [],
      dateOfBirth: '',
      residentialAddress: '',
      profilePhoto: null,
      idCardFront: null,
      idCardBack: null,
      portrait: null,
      facePhoto: null,
      certificates: [],
      identityDocumentConsent: false,
    },
  });

  // Move focus to the new step's heading so screen reader and keyboard users follow along.
  useEffect(() => {
    if (previousStep.current === step) return;
    previousStep.current = step;
    headingRef.current?.focus();
  }, [step]);

  const mutation = useMutation({
    mutationFn: (values: WorkerRegistrationValues) =>
      workerVerificationApi.register(
        {
          fullName: values.fullName,
          email: values.email,
          phoneNumber: values.phoneNumber,
          password: values.password,
          serviceCategoryIds: values.serviceCategoryIds,
          yearsOfExperience: Number(values.yearsOfExperience),
          introduction: values.introduction,
          serviceAreas: values.serviceAreas,
          dateOfBirth: values.dateOfBirth,
          residentialAddress: values.residentialAddress,
          identityDocumentConsent: values.identityDocumentConsent,
          emailVerificationToken: verified?.token ?? '',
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
    onSuccess: (user) => {
      const state: LoginLocationState = {
        registered: true,
        workerPending: true,
        email: user.email,
      };
      navigate('/login', { replace: true, state });
    },
    onError: (error) => {
      const apiError = getApiError(error);
      const fieldErrors = Object.entries(apiError?.fieldErrors ?? {});
      if (apiError?.code === 'EMAIL_NOT_VERIFIED') {
        // The verification expired (60 minutes) or was used: verify the email again.
        setVerified(null);
        methods.setError('email', { message: getErrorMessage(error) });
        setStep(0);
      } else if (
        apiError?.code === 'EMAIL_ALREADY_EXISTS' ||
        apiError?.code === 'PHONE_NUMBER_ALREADY_EXISTS'
      ) {
        const field = apiError.code === 'EMAIL_ALREADY_EXISTS' ? 'email' : 'phoneNumber';
        methods.setError(field, { message: getErrorMessage(error) });
        setStep(0);
      } else if (fieldErrors.length > 0) {
        for (const [key] of fieldErrors) {
          const name = key.replace(/\[\d+\]$/, '') as FieldName;
          methods.setError(name, { message: backendFieldMessage(key) });
        }
        setStep(Math.min(...fieldErrors.map(([key]) => stepOf(key))));
      }
    },
  });

  const sendCode = useMutation({
    mutationFn: authApi.sendEmailCode,
    onSuccess: setCodeSent,
    onError: (error) => {
      const code = getApiError(error)?.code;
      if (code === 'EMAIL_ALREADY_EXISTS') {
        methods.setError('email', { message: getErrorMessage(error) });
      } else if (code === 'PHONE_NUMBER_ALREADY_EXISTS') {
        methods.setError('phoneNumber', { message: getErrorMessage(error) });
      }
    },
  });

  const goNext = async () => {
    const valid = await methods.trigger([...WIZARD_STEP_FIELDS[step]]);
    if (!valid) return;
    if (step === 0) {
      const { email, phoneNumber } = methods.getValues();
      // A verified email skips the code; changing the email requires a new verification.
      if (verified?.email !== normalizeEmail(email)) {
        sendCode.mutate({ email, phoneNumber });
        return;
      }
    }
    setStep((current) => current + 1);
  };

  const onEmailVerified = (token: string) => {
    setVerified({ email: codeSent!.email, token });
    setCodeSent(null);
    setStep(1);
  };

  const onInvalid = (errors: FieldErrors<WorkerRegistrationInput>) => {
    const steps = Object.keys(errors).map(stepOf);
    if (steps.length > 0) setStep(Math.min(...steps));
  };

  const onSubmit = methods.handleSubmit((values) => {
    if (!mutation.isPending) mutation.mutate(values);
  }, onInvalid);

  const failed = mutation.error ?? sendCode.error;
  const apiCode = getApiError(failed)?.code;
  const showBanner =
    failed !== null &&
    (apiCode === undefined ||
      !['EMAIL_ALREADY_EXISTS', 'PHONE_NUMBER_ALREADY_EXISTS', 'EMAIL_NOT_VERIFIED'].includes(
        apiCode,
      ));
  const isLast = step === STEPS.length - 1;
  const enteringCode = step === 0 && codeSent !== null;

  return (
    <FormProvider {...methods}>
      <form noValidate onSubmit={onSubmit} className="grid gap-6" data-wide="">
        <StepIndicator current={step} />

        <div className="grid gap-1">
          <h2 ref={headingRef} tabIndex={-1} className="text-xl font-bold outline-none">
            Bước {step + 1}/{STEPS.length}: {STEPS[step].title}
          </h2>
          <p className="text-sm text-muted-foreground">{STEPS[step].description}</p>
        </div>

        {showBanner && (
          <Alert variant="destructive" role="alert">
            <AlertCircle aria-hidden="true" />
            <p>{getErrorMessage(failed)}</p>
          </Alert>
        )}

        {enteringCode && (
          <EmailCodeVerification
            email={codeSent.email}
            phoneNumber={methods.getValues('phoneNumber')}
            resendAfterSeconds={codeSent.resendAfterSeconds}
            onVerified={onEmailVerified}
            onChangeEmail={() => setCodeSent(null)}
          />
        )}
        {step === 0 && !enteringCode && (
          <>
            {verified && (
              <Alert variant="success" role="status">
                <CheckCircle2 aria-hidden="true" />
                <p>Email {verified.email} đã được xác thực.</p>
              </Alert>
            )}
            <AccountFields />
          </>
        )}
        {step === 1 && <ProfessionalFields />}
        {step === 2 && <IdentityFields />}
        {step === 3 && (
          <div className="grid gap-6">
            <ReviewSummary onEdit={setStep} />
            <ConsentField />
          </div>
        )}

        <div
          className={cn(
            'flex flex-col-reverse gap-3 sm:flex-row sm:justify-between',
            enteringCode && 'hidden',
          )}
        >
          <Button
            type="button"
            variant="outline"
            onClick={() => setStep((current) => current - 1)}
            disabled={step === 0 || mutation.isPending}
            className={cn(step === 0 && 'max-sm:hidden sm:invisible')}
          >
            <ArrowLeft aria-hidden="true" />
            Quay lại
          </Button>
          {isLast ? (
            <Button type="submit" size="lg" disabled={mutation.isPending}>
              {mutation.isPending && <Loader2 className="animate-spin" aria-hidden="true" />}
              {mutation.isPending ? 'Đang gửi hồ sơ...' : 'Gửi hồ sơ đăng ký'}
            </Button>
          ) : (
            <Button type="button" onClick={goNext} disabled={sendCode.isPending}>
              {sendCode.isPending ? (
                <>
                  <Loader2 className="animate-spin" aria-hidden="true" />
                  Đang gửi mã xác thực...
                </>
              ) : (
                <>
                  Tiếp tục
                  <ArrowRight aria-hidden="true" />
                </>
              )}
            </Button>
          )}
        </div>
      </form>
    </FormProvider>
  );
}

function StepIndicator({ current }: { current: number }) {
  return (
    <ol className="grid grid-cols-4 gap-2" aria-label="Các bước đăng ký">
      {STEPS.map((step, index) => {
        const done = index < current;
        const active = index === current;
        return (
          <li
            key={step.title}
            aria-current={active ? 'step' : undefined}
            className="grid justify-items-center gap-1.5 text-center"
          >
            <span
              className={cn(
                'grid size-9 place-items-center rounded-full border bg-card text-sm font-semibold transition-colors',
                done && 'border-primary bg-primary text-highlight',
                active &&
                  'border-primary bg-highlight text-highlight-foreground ring-4 ring-highlight/30',
                !done && !active && 'text-muted-foreground',
              )}
            >
              {done ? <Check className="size-4" aria-hidden="true" /> : index + 1}
            </span>
            <span
              className={cn(
                'hidden text-xs sm:block',
                active ? 'font-medium text-foreground' : 'text-muted-foreground',
              )}
            >
              {step.title}
            </span>
            <span className="sr-only">{done ? ' (đã xong)' : ''}</span>
          </li>
        );
      })}
    </ol>
  );
}

function AccountFields() {
  const {
    register,
    formState: { errors },
  } = useFormContext<WorkerRegistrationInput>();

  return (
    <div className="grid gap-5">
      <FormField id="fullName" label="Họ và tên" error={errors.fullName?.message}>
        <Input
          {...fieldA11y('fullName', errors.fullName?.message)}
          autoComplete="name"
          placeholder="Họ và tên như trên CCCD"
          {...register('fullName')}
        />
      </FormField>
      <div className="grid gap-5 sm:grid-cols-2">
        <FormField id="email" label="Email" error={errors.email?.message}>
          <Input
            {...fieldA11y('email', errors.email?.message)}
            type="email"
            autoComplete="email"
            placeholder="ban@example.com"
            {...register('email')}
          />
        </FormField>
        <FormField id="phoneNumber" label="Số điện thoại" error={errors.phoneNumber?.message}>
          <Input
            {...fieldA11y('phoneNumber', errors.phoneNumber?.message)}
            type="tel"
            inputMode="tel"
            autoComplete="tel"
            placeholder="0901 234 567"
            {...register('phoneNumber')}
          />
        </FormField>
      </div>
      <div className="grid gap-5 sm:grid-cols-2">
        <FormField id="password" label="Mật khẩu" error={errors.password?.message}>
          <PasswordInput
            {...fieldA11y('password', errors.password?.message)}
            autoComplete="new-password"
            {...register('password')}
          />
        </FormField>
        <FormField
          id="confirmPassword"
          label="Xác nhận mật khẩu"
          error={errors.confirmPassword?.message}
        >
          <PasswordInput
            {...fieldA11y('confirmPassword', errors.confirmPassword?.message)}
            autoComplete="new-password"
            {...register('confirmPassword')}
          />
        </FormField>
      </div>
    </div>
  );
}

function ReviewSummary({ onEdit }: { onEdit: (step: number) => void }) {
  const { getValues } = useFormContext<WorkerRegistrationInput>();
  const values = getValues();
  const { data: categories = [] } = useQuery({
    queryKey: serviceCategoryKeys.active,
    queryFn: serviceCategoriesApi.listActive,
    staleTime: 5 * 60_000,
  });
  const categoryNames = categories
    .filter((category) => values.serviceCategoryIds.includes(category.id))
    .map((category) => category.name);

  return (
    <div className="grid gap-4">
      <ReviewSection title="Tài khoản" onEdit={() => onEdit(0)}>
        <ReviewItem label="Họ và tên" value={values.fullName} />
        <ReviewItem label="Email" value={values.email} />
        <ReviewItem label="Số điện thoại" value={values.phoneNumber} />
      </ReviewSection>
      <ReviewSection title="Chuyên môn" onEdit={() => onEdit(1)}>
        <ReviewItem label="Danh mục dịch vụ" value={categoryNames.join(', ')} />
        <ReviewItem label="Kinh nghiệm" value={`${values.yearsOfExperience} năm`} />
        <ReviewItem label="Khu vực phục vụ" value={values.serviceAreas.join(', ')} />
        <ReviewItem label="Giới thiệu" value={values.introduction} wide />
      </ReviewSection>
      <ReviewSection title="Xác minh danh tính" onEdit={() => onEdit(2)}>
        <ReviewItem label="Ngày sinh" value={formatDate(values.dateOfBirth)} />
        <ReviewItem label="Địa chỉ thường trú" value={values.residentialAddress} />
        <ReviewItem label={DOCUMENT_LABEL.PROFILE_PHOTO} value={values.profilePhoto?.name} />
        <ReviewItem label={DOCUMENT_LABEL.ID_CARD_FRONT} value={values.idCardFront?.name} />
        <ReviewItem label={DOCUMENT_LABEL.ID_CARD_BACK} value={values.idCardBack?.name} />
        {values.facePhoto ? (
          <ReviewItem label={DOCUMENT_LABEL.FACE_PHOTO} value="Đã chụp" />
        ) : (
          <ReviewItem label={DOCUMENT_LABEL.PORTRAIT} value={values.portrait?.name} />
        )}
        <ReviewItem
          label={DOCUMENT_LABEL.CERTIFICATE}
          value={
            values.certificates.length > 0
              ? values.certificates.map((file) => file.name).join(', ')
              : 'Không có'
          }
          wide
        />
      </ReviewSection>
    </div>
  );
}

function ReviewSection({
  title,
  onEdit,
  children,
}: {
  title: string;
  onEdit: () => void;
  children: ReactNode;
}) {
  return (
    <section className="rounded-2xl border bg-background/60 p-4">
      <div className="mb-3 flex items-center justify-between gap-2">
        <h3 className="font-semibold">{title}</h3>
        <Button type="button" variant="ghost" size="sm" onClick={onEdit}>
          <Pencil aria-hidden="true" />
          Sửa<span className="sr-only"> {title}</span>
        </Button>
      </div>
      <dl className="grid gap-3 text-sm sm:grid-cols-2">{children}</dl>
    </section>
  );
}

function ReviewItem({ label, value, wide }: { label: string; value?: string; wide?: boolean }) {
  return (
    <div className={cn('min-w-0', wide && 'sm:col-span-2')}>
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-medium break-words whitespace-pre-line">{value || '—'}</dd>
    </div>
  );
}
