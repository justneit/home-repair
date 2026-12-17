import { Check, Sparkles } from 'lucide-react';
import { useEffect } from 'react';
import { useFormContext, useWatch } from 'react-hook-form';
import { IconTile } from '@/components/IconTile';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { AiIssueAssistant } from '@/features/ai/components/AiIssueAssistant';
import { categoryIcon } from '@/features/service-categories/lib/category-icon';
import type { ServiceCategory } from '@/features/service-categories/types/service-category';
import { AttachmentPicker } from '@/features/service-requests/components/AttachmentPicker';
import { issueSuggestions, suggestTitle } from '@/features/service-requests/lib/issue-suggestions';
import type { RequestFormValues } from '@/features/service-requests/lib/request-form';
import type { RequestAttachment } from '@/features/service-requests/types';
import { cn } from '@/lib/utils';

export interface AttachmentState {
  files: File[];
  setFiles: (files: File[]) => void;
  existing?: RequestAttachment[];
  removed?: number[];
  toggleRemoved?: (id: number) => void;
  error?: string;
  setError: (message: string | undefined) => void;
}

/** Step 1: category, common issues, description, suggested title and optional media. */
export function NeedsStep({
  categories,
  categoriesState,
  attachments,
}: {
  categories: Pick<ServiceCategory, 'id' | 'name'>[];
  categoriesState: { pending: boolean; error: boolean; retry: () => void };
  attachments: AttachmentState;
}) {
  const {
    register,
    setValue,
    control,
    formState: { errors },
  } = useFormContext<RequestFormValues>();
  const [categoryId, issue, description, titleEdited] = useWatch({
    control,
    name: ['categoryId', 'issue', 'description', 'titleEdited'],
  });
  const category = categories.find(({ id }) => String(id) === categoryId);
  const suggestions = issueSuggestions(category?.name);
  const suggestedTitle = suggestTitle(issue, description, category?.name);

  // A preselected service that is not (or no longer) offered must be chosen again.
  useEffect(() => {
    if (!categoriesState.pending && categoryId && !category) setValue('categoryId', '');
  }, [categoriesState.pending, categoryId, category, setValue]);

  // Keep the title in sync with the suggestion until the customer writes their own.
  useEffect(() => {
    if (!titleEdited) setValue('title', suggestedTitle, { shouldValidate: false });
  }, [suggestedTitle, titleEdited, setValue]);

  function chooseIssue(next: string) {
    const selected = issue === next ? null : next;
    setValue('issue', selected, { shouldDirty: true });
    if (selected && description.trim() === '') {
      setValue('description', `${selected}. `, { shouldDirty: true });
    }
  }

  const descriptionLength = description.trim().length;

  return (
    <div className="grid gap-7">
      <fieldset className="grid min-w-0 gap-3">
        <legend className="mb-3 text-sm font-semibold">Bạn cần sửa gì?</legend>
        {categoriesState.pending ? (
          <p role="status" className="text-sm text-muted-foreground">
            Đang tải loại dịch vụ…
          </p>
        ) : categoriesState.error ? (
          <div className="flex flex-wrap items-center gap-3 text-sm">
            <p role="alert">Chưa tải được loại dịch vụ.</p>
            <Button variant="outline" size="sm" onClick={categoriesState.retry}>
              Thử lại
            </Button>
          </div>
        ) : (
          <div
            className="grid grid-cols-2 gap-2 sm:grid-cols-3"
            aria-describedby={errors.categoryId ? 'request-category-error' : undefined}
          >
            {categories.map(({ id, name }) => (
              <label
                key={id}
                className="flex min-h-14 cursor-pointer items-center gap-2.5 rounded-xl border bg-card p-2.5 text-sm font-semibold transition-colors hover:border-primary/40 has-checked:border-primary has-checked:bg-highlight/20 has-focus-visible:ring-[3px] has-focus-visible:ring-ring/40"
              >
                <input
                  type="radio"
                  value={String(id)}
                  className="sr-only"
                  {...register('categoryId', {
                    onChange: () => setValue('issue', null),
                  })}
                />
                <IconTile icon={categoryIcon(name)} className="size-9 shrink-0" />
                <span className="min-w-0 wrap-anywhere">{name}</span>
              </label>
            ))}
          </div>
        )}
        {errors.categoryId && (
          <p id="request-category-error" className="text-sm text-destructive">
            {errors.categoryId.message}
          </p>
        )}
      </fieldset>

      {suggestions.length > 0 && (
        <div className="grid gap-2">
          <p id="request-issues" className="text-sm font-semibold">
            Vấn đề thường gặp{' '}
            <span className="font-normal text-muted-foreground">(chọn nhanh nếu phù hợp)</span>
          </p>
          <ul aria-labelledby="request-issues" className="flex flex-wrap gap-2">
            {suggestions.map((suggestion) => {
              const selected = issue === suggestion;
              return (
                <li key={suggestion}>
                  <button
                    type="button"
                    aria-pressed={selected}
                    onClick={() => chooseIssue(suggestion)}
                    className={cn(
                      'inline-flex min-h-10 items-center gap-1.5 rounded-full border px-3.5 text-sm font-semibold transition-colors outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40',
                      selected
                        ? 'border-primary bg-highlight text-highlight-foreground'
                        : 'bg-card',
                    )}
                  >
                    {selected && <Check className="size-4" aria-hidden="true" />}
                    {suggestion}
                  </button>
                </li>
              );
            })}
          </ul>
        </div>
      )}

      <div className="grid gap-2">
        <Label htmlFor="request-description">Mô tả vấn đề</Label>
        <p id="request-description-hint" className="text-xs text-muted-foreground">
          Kể như khi nói chuyện với thợ: hư ở đâu, từ khi nào, bạn đã thử gì.
        </p>
        <Textarea
          {...fieldA11y('request-description', errors.description?.message)}
          aria-describedby={
            errors.description
              ? 'request-description-hint request-description-error'
              : 'request-description-hint'
          }
          rows={5}
          maxLength={2000}
          placeholder="Ví dụ: Vòi nước ở bồn rửa chén nhỏ giọt liên tục từ hôm qua, đã siết lại nhưng không hết."
          {...register('description')}
        />
        <div className="flex justify-between gap-3 text-xs">
          <span id="request-description-error" className="text-destructive">
            {errors.description?.message}
          </span>
          <span className="shrink-0 text-muted-foreground" aria-hidden="true">
            {descriptionLength}/2000
          </span>
        </div>
      </div>

      <AiIssueAssistant
        description={description}
        selectedCategoryId={categoryId}
        onApplyCategory={(nextCategoryId) => {
          setValue('categoryId', nextCategoryId, { shouldDirty: true, shouldValidate: true });
          setValue('issue', null);
        }}
      />

      <div className="grid gap-2">
        <Label htmlFor="request-title">Tiêu đề yêu cầu</Label>
        <p
          id="request-title-hint"
          className="flex items-center gap-1.5 text-xs text-muted-foreground"
        >
          <Sparkles className="size-3.5 shrink-0" aria-hidden="true" />
          {titleEdited
            ? 'Bạn đã tự đặt tiêu đề.'
            : 'Homivo tự gợi ý từ nội dung bạn nhập. Bạn có thể sửa nếu muốn.'}
        </p>
        <Input
          {...fieldA11y('request-title', errors.title?.message)}
          aria-describedby={
            errors.title ? 'request-title-hint request-title-error' : 'request-title-hint'
          }
          maxLength={120}
          {...register('title', { onChange: () => setValue('titleEdited', true) })}
        />
        {titleEdited && suggestedTitle && (
          <Button
            variant="link"
            size="sm"
            className="h-auto w-fit px-0"
            onClick={() => {
              setValue('titleEdited', false);
              setValue('title', suggestedTitle, { shouldValidate: true });
            }}
          >
            Dùng tiêu đề gợi ý: “{suggestedTitle}”
          </Button>
        )}
        {errors.title && (
          <p id="request-title-error" className="text-sm text-destructive">
            {errors.title.message}
          </p>
        )}
      </div>

      <AttachmentPicker
        files={attachments.files}
        onFilesChange={attachments.setFiles}
        existing={attachments.existing}
        removed={attachments.removed}
        onToggleRemoved={attachments.toggleRemoved}
        error={attachments.error}
        onError={attachments.setError}
      />
    </div>
  );
}
