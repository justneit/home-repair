import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowLeft,
  ArrowRight,
  Check,
  CheckCircle2,
  Loader2,
  LogIn,
} from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { FormProvider, useForm, useWatch, type FieldErrors } from 'react-hook-form';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { Alert } from '@/components/ui/alert';
import { Button, buttonVariants } from '@/components/ui/button';
import type { LoginLocationState } from '@/features/auth/components/LoginForm';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import { useActiveServiceCategories } from '@/features/service-categories/api/use-active-service-categories';
import {
  serviceRequestKeys,
  serviceRequestsApi,
} from '@/features/service-requests/api/service-requests-api';
import { LocationTimeStep } from '@/features/service-requests/components/LocationTimeStep';
import { NeedsStep } from '@/features/service-requests/components/NeedsStep';
import { ReviewStep } from '@/features/service-requests/components/ReviewStep';
import {
  clearDraft,
  draftFilesInMemory,
  keepDraftFiles,
  loadDraft,
  newClientRequestId,
  saveDraft,
  type RequestDraft,
} from '@/features/service-requests/lib/draft';
import {
  CURRENT_ADDRESS,
  EMPTY_FORM,
  requestFormSchema,
  STEP_FIELDS,
  stepOfField,
  toPayload,
  type RequestField,
  type RequestFormValues,
} from '@/features/service-requests/lib/request-form';
import { REQUEST_ROUTES } from '@/features/service-requests/request-routes';
import type { ServiceRequestDetail } from '@/features/service-requests/types';
import { cn } from '@/lib/utils';

const STEPS = [
  { title: 'Nhu cầu sửa chữa', description: 'Chọn dịch vụ và kể cho thợ biết vấn đề bạn gặp.' },
  { title: 'Địa điểm và thời gian', description: 'Nơi cần sửa và thời gian bạn mong muốn.' },
  { title: 'Xem lại', description: 'Kiểm tra thông tin trước khi gửi.' },
];

type WizardProps =
  | { mode: 'create'; initialCategoryId?: string }
  | {
      mode: 'edit';
      request: ServiceRequestDetail;
      onSaved: (request: ServiceRequestDetail) => void;
    };

function initialDraft(categoryId: string | undefined): RequestDraft {
  const draft = loadDraft() ?? {
    clientRequestId: newClientRequestId(),
    values: EMPTY_FORM,
    step: 0,
    fileCount: 0,
  };
  const values = { ...EMPTY_FORM, ...draft.values };
  if (categoryId && /^\d+$/u.test(categoryId) && categoryId !== values.categoryId) {
    // Entering from a service CTA selects that service; the rest of the draft stays.
    return { ...draft, values: { ...values, categoryId, issue: null } };
  }
  return { ...draft, values };
}

function valuesFrom(request: ServiceRequestDetail): RequestFormValues {
  const specific = request.schedule.type === 'SPECIFIC';
  return {
    categoryId: String(request.category.id),
    issue: null,
    title: request.title,
    titleEdited: true,
    description: request.description,
    addressId: CURRENT_ADDRESS,
    scheduleType: request.schedule.type,
    preferredDate: specific ? (request.schedule.preferredDate ?? '') : '',
    preferredTime: specific ? (request.schedule.preferredTime ?? '').slice(0, 5) : '',
    estimatedBudget: request.estimatedBudget ? String(request.estimatedBudget) : '',
  };
}

/**
 * The three-step request form, used to publish a new request and to edit an open one. A new
 * request is kept as a draft (see `lib/draft.ts`) so guests can describe their need first and
 * continue after signing in.
 */
export function ServiceRequestWizard(props: WizardProps) {
  const isCreate = props.mode === 'create';
  const editing = props.mode === 'edit' ? props.request : undefined;
  const { user } = useAuth();
  const client = useQueryClient();
  const [draft] = useState(() => (isCreate ? initialDraft(props.initialCategoryId) : null));
  const methods = useForm<RequestFormValues>({
    resolver: zodResolver(requestFormSchema),
    defaultValues: draft ? draft.values : valuesFrom(editing!),
  });
  const [step, setStep] = useState(() =>
    draft && user?.role === 'CUSTOMER' ? Math.min(draft.step, STEPS.length - 1) : 0,
  );
  const [resumeAt, setResumeAt] = useState(0);
  const [files, setFiles] = useState<File[]>(() => (draft ? draftFilesInMemory() : []));
  const [lostFiles, setLostFiles] = useState(() =>
    Boolean(draft && draft.fileCount > 0 && draftFilesInMemory().length === 0),
  );
  const [removed, setRemoved] = useState<number[]>([]);
  const [attachmentError, setAttachmentError] = useState<string>();
  const [askToSignIn, setAskToSignIn] = useState(false);
  const [created, setCreated] = useState<ServiceRequestDetail | null>(null);
  const headingRef = useRef<HTMLHeadingElement>(null);
  const firstRender = useRef(true);
  const promptRef = useRef<HTMLHeadingElement>(null);

  const categories = useActiveServiceCategories();
  const categoryOptions = [...(categories.data ?? [])];
  if (editing && !categoryOptions.some(({ id }) => id === editing.category.id)) {
    categoryOptions.push({
      ...editing.category,
      description: null,
      active: false,
      displayOrder: 0,
    });
  }

  const values = useWatch({ control: methods.control });
  useEffect(() => {
    if (!draft || created) return;
    keepDraftFiles(files);
    saveDraft({
      clientRequestId: draft.clientRequestId,
      values: { ...EMPTY_FORM, ...values } as RequestFormValues,
      step: Math.max(step, resumeAt),
      fileCount: files.length,
    });
  }, [draft, created, values, step, resumeAt, files]);

  // Move focus to the new step's heading so keyboard and screen reader users follow along.
  useEffect(() => {
    if (firstRender.current) {
      firstRender.current = false;
      return;
    }
    headingRef.current?.focus();
  }, [step, created]);

  useEffect(() => {
    if (askToSignIn) promptRef.current?.focus();
  }, [askToSignIn]);

  const mutation = useMutation({
    mutationFn: (formValues: RequestFormValues) =>
      editing
        ? serviceRequestsApi.update(
            editing.id,
            toPayload(formValues, { removedAttachmentIds: removed }),
            files,
          )
        : serviceRequestsApi.create(
            toPayload(formValues, { clientRequestId: draft!.clientRequestId }),
            files,
          ),
    async onSuccess(request) {
      client.setQueryData(serviceRequestKeys.detail(request.id), request);
      await client.invalidateQueries({ queryKey: serviceRequestKeys.all, refetchType: 'none' });
      if (props.mode === 'edit') {
        props.onSaved(request);
      } else {
        clearDraft();
        setCreated(request);
      }
    },
    onError(error) {
      if (getApiError(error)?.code === 'SERVICE_REQUEST_DUPLICATE') return;
      const fieldErrors = Object.entries(getApiError(error)?.fieldErrors ?? {});
      if (fieldErrors.length === 0) return;
      for (const [field, message] of fieldErrors) {
        if (field === 'attachments' || field === 'removedAttachmentIds') {
          setAttachmentError(message);
        } else if (field in EMPTY_FORM) {
          methods.setError(field as RequestField, { message });
        }
      }
      setStep(Math.min(...fieldErrors.map(([field]) => stepOfField(field))));
    },
  });

  async function goNext() {
    const valid = await methods.trigger(STEP_FIELDS[step]);
    if (!valid) return;
    if (step === 0 && isCreate && user?.role !== 'CUSTOMER') {
      setResumeAt(1);
      setAskToSignIn(true);
      return;
    }
    setStep(step + 1);
  }

  function onInvalid(errors: FieldErrors<RequestFormValues>) {
    const steps = Object.keys(errors).map(stepOfField);
    if (steps.length > 0) setStep(Math.min(...steps));
  }

  // Synchronous guard: a second click can arrive before the pending state has rendered.
  const submitting = useRef(false);
  function submit() {
    if (submitting.current || created) return;
    submitting.current = true;
    void methods
      .handleSubmit(
        // Errors are shown through the mutation's own state.
        (formValues) => mutation.mutateAsync(formValues).catch(() => undefined),
        onInvalid,
      )()
      .finally(() => {
        submitting.current = false;
      });
  }

  if (created) {
    return (
      <div className="grid justify-items-start gap-4" role="status">
        <IconTile icon={CheckCircle2} tone="highlight" size="lg" />
        <h2 ref={headingRef} tabIndex={-1} className="text-2xl font-bold outline-none">
          Đã đăng yêu cầu sửa chữa
        </h2>
        <p className="max-w-xl text-muted-foreground">
          Yêu cầu “{created.title}” đang mở. Bạn có thể theo dõi, chỉnh sửa hoặc hủy yêu cầu bất cứ
          lúc nào khi yêu cầu còn mở.
        </p>
        <div className="flex flex-wrap gap-2">
          <Link
            to={REQUEST_ROUTES.detail(created.id)}
            className={buttonVariants({ variant: 'highlight' })}
          >
            Theo dõi yêu cầu
          </Link>
          <Link to={REQUEST_ROUTES.list} className={buttonVariants({ variant: 'outline' })}>
            Xem tất cả yêu cầu
          </Link>
        </div>
      </div>
    );
  }

  const isLast = step === STEPS.length - 1;
  const categoryName = categoryOptions.find(
    ({ id }) => String(id) === methods.getValues('categoryId'),
  )?.name;
  const keptAttachments = (editing?.attachments ?? []).filter(({ id }) => !removed.includes(id));
  const duplicateId = Number(getApiError(mutation.error)?.fieldErrors?.existingRequestId);
  const signInState: LoginLocationState = { from: REQUEST_ROUTES.create };

  return (
    <FormProvider {...methods}>
      <div className="grid gap-6" aria-busy={mutation.isPending}>
        <StepIndicator current={step} />
        <div className="grid gap-1">
          <h2 ref={headingRef} tabIndex={-1} className="text-xl font-bold outline-none">
            Bước {step + 1}/{STEPS.length}: {STEPS[step].title}
          </h2>
          <p className="text-sm text-muted-foreground">{STEPS[step].description}</p>
        </div>

        {lostFiles && (
          <Alert variant="warning">
            <AlertTriangle aria-hidden="true" />
            <p>
              Ảnh hoặc video đã chọn không được giữ lại sau khi tải lại trang. Vui lòng chọn lại.
            </p>
          </Alert>
        )}
        {mutation.isError && (
          <AccountFeedback
            error={mutation.error}
            message={
              getApiError(mutation.error)?.code === 'FILE_TOO_LARGE'
                ? 'Tệp tải lên quá lớn. Ảnh tối đa 5 MB, video tối đa 20 MB.'
                : getErrorMessage(mutation.error)
            }
          />
        )}

        {mutation.isError && Number.isSafeInteger(duplicateId) && duplicateId > 0 && (
          <Link
            to={REQUEST_ROUTES.detail(duplicateId)}
            className={buttonVariants({ variant: 'outline', className: 'w-fit' })}
          >
            Xem yêu cầu đã đăng #{duplicateId}
          </Link>
        )}
        {step === 0 && (
          <NeedsStep
            categories={categoryOptions}
            categoriesState={{
              pending: categories.isPending,
              error: categories.isError,
              retry: () => void categories.refetch(),
            }}
            attachments={{
              files,
              setFiles: (next) => {
                setLostFiles(false);
                setFiles(next);
              },
              existing: editing?.attachments,
              removed,
              toggleRemoved: (id) =>
                setRemoved((current) =>
                  current.includes(id) ? current.filter((value) => value !== id) : [...current, id],
                ),
              error: attachmentError,
              setError: setAttachmentError,
            }}
          />
        )}
        {step === 1 && <LocationTimeStep currentAddress={editing?.address} />}
        {step === 2 && (
          <ReviewStep
            categoryName={categoryName}
            attachmentNames={[
              ...keptAttachments.map(({ originalFilename }) => originalFilename),
              ...files.map(({ name }) => name),
            ]}
            currentAddress={editing?.address}
            onEdit={setStep}
          />
        )}

        {askToSignIn && (
          <section
            aria-labelledby="request-sign-in"
            className="grid gap-3 rounded-2xl border bg-secondary p-4 sm:p-5"
          >
            <h3
              ref={promptRef}
              id="request-sign-in"
              tabIndex={-1}
              className="flex items-center gap-2 font-bold outline-none"
            >
              <LogIn className="size-4" aria-hidden="true" /> Đăng nhập để tiếp tục
            </h3>
            <p className="text-sm text-foreground">
              {user
                ? 'Chỉ tài khoản khách hàng mới có thể đăng yêu cầu sửa chữa.'
                : 'Bản nháp đã được lưu. Sau khi đăng nhập hoặc tạo tài khoản khách hàng, bạn sẽ quay lại đây để chọn địa chỉ và thời gian.'}
            </p>
            {!user && (
              <div className="flex flex-wrap gap-2">
                <Link to="/login" state={signInState} className={buttonVariants()}>
                  Đăng nhập
                </Link>
                <Link
                  to="/register?role=customer"
                  state={signInState}
                  className={buttonVariants({ variant: 'outline' })}
                >
                  Tạo tài khoản
                </Link>
              </div>
            )}
          </section>
        )}

        <div className="flex flex-col-reverse gap-3 border-t pt-5 sm:flex-row sm:justify-between">
          <Button
            variant="outline"
            onClick={() => setStep(step - 1)}
            disabled={step === 0 || mutation.isPending}
            className={cn(step === 0 && 'max-sm:hidden sm:invisible')}
          >
            <ArrowLeft aria-hidden="true" />
            Quay lại
          </Button>
          {isLast ? (
            <Button variant="highlight" size="lg" onClick={submit} disabled={mutation.isPending}>
              {mutation.isPending && (
                <Loader2 className="motion-safe:animate-spin" aria-hidden="true" />
              )}
              {mutation.isPending
                ? editing
                  ? 'Đang lưu…'
                  : 'Đang đăng yêu cầu…'
                : editing
                  ? 'Lưu thay đổi'
                  : 'Đăng yêu cầu'}
            </Button>
          ) : (
            <Button onClick={() => void goNext()}>
              Tiếp tục
              <ArrowRight aria-hidden="true" />
            </Button>
          )}
        </div>
      </div>
    </FormProvider>
  );
}

function StepIndicator({ current }: { current: number }) {
  return (
    <ol className="grid grid-cols-3 gap-2" aria-label="Các bước tạo yêu cầu">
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
                'text-xs',
                active ? 'font-semibold text-foreground' : 'text-muted-foreground',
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
