import { useQuery } from '@tanstack/react-query';
import { AlertCircle, Check, Loader2 } from 'lucide-react';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import {
  serviceCategoriesApi,
  serviceCategoryKeys,
} from '@/features/service-categories/api/service-categories-api';

/** Multi-select of the active service categories, loaded from the backend. */
export function ServiceCategoryPicker({
  value,
  onChange,
  error,
}: {
  value: number[];
  onChange: (ids: number[]) => void;
  error?: string;
}) {
  const query = useQuery({
    queryKey: serviceCategoryKeys.active,
    queryFn: serviceCategoriesApi.listActive,
    staleTime: 5 * 60_000,
  });

  const toggle = (id: number, checked: boolean) =>
    onChange(checked ? [...value, id] : value.filter((item) => item !== id));

  return (
    <fieldset
      className="grid gap-3"
      aria-describedby={error ? 'serviceCategoryIds-error' : undefined}
    >
      <legend className="mb-1 text-sm font-medium">Danh mục dịch vụ</legend>
      {query.isPending && (
        <p className="flex items-center gap-2 text-sm text-muted-foreground" role="status">
          <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          Đang tải danh mục...
        </p>
      )}
      {query.isError && (
        <Alert variant="destructive" role="alert">
          <AlertCircle aria-hidden="true" />
          <div className="grid gap-2">
            <p>Không tải được danh mục dịch vụ.</p>
            <Button type="button" size="sm" variant="outline" onClick={() => query.refetch()}>
              Thử lại
            </Button>
          </div>
        </Alert>
      )}
      {query.data && (
        <div className="grid gap-2 sm:grid-cols-2">
          {query.data.map((category) => (
            <label
              key={category.id}
              className="flex cursor-pointer items-start gap-3 rounded-xl border bg-card p-3 text-sm transition-colors hover:border-primary/40 has-checked:border-primary has-checked:bg-highlight/20 has-focus-visible:ring-[3px] has-focus-visible:ring-ring/40"
            >
              <input
                type="checkbox"
                className="peer sr-only"
                value={category.id}
                checked={value.includes(category.id)}
                onChange={(event) => toggle(category.id, event.target.checked)}
              />
              <span
                className="mt-0.5 grid size-4 shrink-0 place-items-center rounded-[5px] border border-input bg-card text-transparent peer-checked:border-primary peer-checked:bg-primary peer-checked:text-highlight"
                aria-hidden="true"
              >
                <Check className="size-3" />
              </span>
              <span className="grid gap-0.5">
                <span className="font-medium">{category.name}</span>
                {category.description && (
                  <span className="text-muted-foreground">{category.description}</span>
                )}
              </span>
            </label>
          ))}
        </div>
      )}
      {error && (
        <p id="serviceCategoryIds-error" className="text-sm text-destructive">
          {error}
        </p>
      )}
    </fieldset>
  );
}
