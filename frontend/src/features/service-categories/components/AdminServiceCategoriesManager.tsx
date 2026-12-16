import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, Loader2, Pencil, Plus, Power, PowerOff } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { Alert } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { FormField } from '@/features/auth/components/FormField';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import {
  serviceCategoriesApi,
  serviceCategoryKeys,
} from '@/features/service-categories/api/service-categories-api';
import type { ServiceCategory } from '@/features/service-categories/types/service-category';

const categorySchema = z.object({
  name: z.string().trim().min(1, 'Vui lòng nhập tên danh mục').max(100, 'Tối đa 100 ký tự'),
  description: z.string().trim().max(500, 'Tối đa 500 ký tự'),
  displayOrder: z
    .string()
    .trim()
    .regex(/^\d{1,5}$/, 'Thứ tự là số nguyên từ 0 đến 10000')
    .refine((value) => Number(value) <= 10000, 'Thứ tự là số nguyên từ 0 đến 10000'),
});
type CategoryFormValues = z.infer<typeof categorySchema>;

/** Create, edit, activate and deactivate service categories. Categories are never deleted. */
export function AdminServiceCategoriesManager() {
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState<ServiceCategory | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const list = useQuery({
    queryKey: serviceCategoryKeys.admin,
    queryFn: serviceCategoriesApi.listAll,
  });

  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: serviceCategoryKeys.admin });
    queryClient.invalidateQueries({ queryKey: serviceCategoryKeys.active });
  };

  const toggle = useMutation({
    mutationFn: (category: ServiceCategory) =>
      serviceCategoriesApi.setActive(category.id, !category.active),
    onSuccess: (category) => {
      refresh();
      setMessage(
        category.active
          ? `Đã kích hoạt “${category.name}”.`
          : `Đã ngừng “${category.name}”. Hồ sơ cũ vẫn giữ danh mục này.`,
      );
    },
  });

  return (
    <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
      <Card className="order-2 lg:order-1">
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Tất cả danh mục
          </CardTitle>
        </CardHeader>
        <CardContent className="grid gap-4">
          {message && (
            <Alert variant="success" role="status">
              <p>{message}</p>
            </Alert>
          )}
          {(list.isError || toggle.isError) && (
            <Alert variant="destructive" role="alert">
              <AlertCircle aria-hidden="true" />
              <p>{getErrorMessage(list.error ?? toggle.error)}</p>
            </Alert>
          )}
          {list.isPending && (
            <p className="flex items-center gap-2 text-sm text-muted-foreground" role="status">
              <Loader2 className="size-4 animate-spin" aria-hidden="true" />
              Đang tải...
            </p>
          )}
          {list.data && (
            <ul className="divide-y overflow-hidden rounded-xl border">
              {list.data.map((category) => (
                <li
                  key={category.id}
                  className="flex flex-col gap-3 p-4 sm:flex-row sm:items-center"
                >
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-medium">{category.name}</span>
                      <Badge variant={category.active ? 'success' : 'muted'}>
                        {category.active ? 'Đang hoạt động' : 'Ngừng hoạt động'}
                      </Badge>
                    </div>
                    <p className="text-sm text-muted-foreground">
                      {category.description || 'Không có mô tả'} · Thứ tự {category.displayOrder}
                    </p>
                  </div>
                  <div className="flex gap-2">
                    <Button
                      variant="outline"
                      size="sm"
                      onClick={() => {
                        setEditing(category);
                        setMessage(null);
                      }}
                    >
                      <Pencil aria-hidden="true" />
                      Sửa<span className="sr-only"> {category.name}</span>
                    </Button>
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={toggle.isPending}
                      onClick={() => toggle.mutate(category)}
                    >
                      {category.active ? (
                        <PowerOff aria-hidden="true" />
                      ) : (
                        <Power aria-hidden="true" />
                      )}
                      {category.active ? 'Ngừng' : 'Kích hoạt'}
                      <span className="sr-only"> {category.name}</span>
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>

      <Card className="order-1 h-fit lg:order-2">
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            {editing ? 'Sửa danh mục' : 'Thêm danh mục'}
          </CardTitle>
        </CardHeader>
        <CardContent>
          <CategoryForm
            key={editing?.id ?? 'new'}
            category={editing}
            onDone={(saved) => {
              refresh();
              setEditing(null);
              setMessage(editing ? `Đã cập nhật “${saved.name}”.` : `Đã thêm “${saved.name}”.`);
            }}
            onCancel={editing ? () => setEditing(null) : undefined}
          />
        </CardContent>
      </Card>
    </div>
  );
}

function CategoryForm({
  category,
  onDone,
  onCancel,
}: {
  category: ServiceCategory | null;
  onDone: (saved: ServiceCategory) => void;
  onCancel?: () => void;
}) {
  const {
    register,
    handleSubmit,
    setError,
    reset,
    formState: { errors },
  } = useForm<CategoryFormValues>({
    resolver: zodResolver(categorySchema),
    defaultValues: {
      name: category?.name ?? '',
      description: category?.description ?? '',
      displayOrder: String(category?.displayOrder ?? 100),
    },
  });

  const mutation = useMutation({
    mutationFn: (values: CategoryFormValues) => {
      const payload = {
        name: values.name,
        description: values.description || null,
        displayOrder: Number(values.displayOrder),
      };
      return category
        ? serviceCategoriesApi.update(category.id, payload)
        : serviceCategoriesApi.create(payload);
    },
    onSuccess: (saved) => {
      if (!category) reset();
      onDone(saved);
    },
    onError: (error) => {
      if (getApiError(error)?.code === 'SERVICE_CATEGORY_NAME_EXISTS') {
        setError('name', { message: getErrorMessage(error) });
      }
    },
  });

  const showBanner =
    mutation.isError && getApiError(mutation.error)?.code !== 'SERVICE_CATEGORY_NAME_EXISTS';

  return (
    <form
      noValidate
      className="grid gap-4"
      onSubmit={handleSubmit((values) => {
        if (!mutation.isPending) mutation.mutate(values);
      })}
    >
      {showBanner && (
        <Alert variant="destructive" role="alert">
          <AlertCircle aria-hidden="true" />
          <p>{getErrorMessage(mutation.error)}</p>
        </Alert>
      )}
      <FormField id="category-name" label="Tên danh mục" error={errors.name?.message}>
        <Input {...fieldA11y('category-name', errors.name?.message)} {...register('name')} />
      </FormField>
      <FormField id="category-description" label="Mô tả" error={errors.description?.message}>
        <Textarea
          {...fieldA11y('category-description', errors.description?.message)}
          rows={3}
          {...register('description')}
        />
      </FormField>
      <FormField id="category-order" label="Thứ tự hiển thị" error={errors.displayOrder?.message}>
        <Input
          {...fieldA11y('category-order', errors.displayOrder?.message)}
          type="number"
          inputMode="numeric"
          min={0}
          max={10000}
          {...register('displayOrder')}
        />
      </FormField>
      <div className="flex gap-2">
        <Button type="submit" disabled={mutation.isPending}>
          {mutation.isPending ? (
            <Loader2 className="animate-spin" aria-hidden="true" />
          ) : (
            !category && <Plus aria-hidden="true" />
          )}
          {category ? 'Lưu thay đổi' : 'Thêm danh mục'}
        </Button>
        {onCancel && (
          <Button type="button" variant="outline" onClick={onCancel}>
            Hủy
          </Button>
        )}
      </div>
    </form>
  );
}
