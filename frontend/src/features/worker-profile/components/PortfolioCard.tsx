import { Images, Pencil, Plus, Trash2 } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { IconTile } from '@/components/IconTile';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import {
  workerProfileApi,
  type PortfolioDetails,
  type PortfolioItem,
} from '../api/worker-profile-api';
import { useProfileMutation } from '../api/use-profile-mutation';
import { getApiError } from '@/features/auth/lib/error-messages';
import { WorkerPhoto } from './WorkerPhoto';

const MAX_ITEMS = 12;
const MAX_BYTES = 5 * 1024 * 1024;
export const portfolioNotice =
  'Ảnh công việc do thợ tự đăng. Homivo chưa xác minh các công việc này.';

function PortfolioForm({
  item,
  onSave,
  onCancel,
  error,
  pending,
}: {
  item?: PortfolioItem;
  error: unknown;
  pending: boolean;
  onSave: (details: PortfolioDetails, photo: File | null) => void;
  onCancel: () => void;
}) {
  const id = useId();
  const [photo, setPhoto] = useState<File | null>(null);
  const [photoError, setPhotoError] = useState('');
  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (pending || (!item && (!photo || photoError))) return;
    const values = new FormData(event.currentTarget);
    onSave(
      {
        title: String(values.get('title')).trim(),
        description: String(values.get('description')).trim(),
      },
      photo,
    );
  };

  return (
    <form onSubmit={submit} className="grid gap-4">
      {!item && (
        <div className="grid gap-2">
          <Label htmlFor={id + '-photo'}>Ảnh công việc (JPG hoặc PNG, tối đa 5 MB)</Label>
          <Input
            type="file"
            id={id + '-photo'}
            accept="image/jpeg,image/png"
            required
            disabled={pending}
            aria-invalid={Boolean(photoError)}
            aria-describedby={photoError ? id + '-photo-error' : undefined}
            onChange={(event) => {
              const file = event.target.files?.[0] ?? null;
              setPhoto(file);
              setPhotoError(file && file.size > MAX_BYTES ? 'Ảnh vượt quá 5 MB.' : '');
            }}
          />
          {photoError && (
            <p id={id + '-photo-error'} className="text-sm text-destructive-strong">
              {photoError}
            </p>
          )}
        </div>
      )}
      <div className="grid gap-2">
        <Label htmlFor={id + '-title'}>Tiêu đề (không bắt buộc)</Label>
        <Input
          id={id + '-title'}
          name="title"
          defaultValue={item?.title}
          maxLength={100}
          disabled={pending}
        />
      </div>
      <div className="grid gap-2">
        <Label htmlFor={id + '-description'}>Mô tả (không bắt buộc)</Label>
        <Textarea
          id={id + '-description'}
          name="description"
          defaultValue={item?.description}
          maxLength={1000}
          rows={3}
          disabled={pending}
        />
      </div>
      <AccountFeedback error={error} message={getApiError(error)?.fieldErrors?.photo} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={pending || (!item && (!photo || Boolean(photoError)))}>
          {pending ? 'Đang lưu…' : item ? 'Lưu thay đổi' : 'Tải ảnh lên'}
        </Button>
        <Button type="button" variant="outline" onClick={onCancel} disabled={pending}>
          Hủy
        </Button>
      </div>
    </form>
  );
}

export function PortfolioCard({ items }: { items: PortfolioItem[] }) {
  const [adding, setAdding] = useState(false);
  const [editing, setEditing] = useState<number>();
  const [deleting, setDeleting] = useState<PortfolioItem>();
  const [message, setMessage] = useState('');
  const add = useProfileMutation(workerProfileApi.addPortfolio);
  const edit = useProfileMutation(workerProfileApi.updatePortfolio);
  const remove = useProfileMutation(workerProfileApi.deletePortfolio);
  const close = () => {
    setAdding(false);
    setEditing(undefined);
    add.reset();
    edit.reset();
  };

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-3">
          <IconTile icon={Images} />
          <CardTitle as="h2">Ảnh công việc</CardTitle>
        </div>
        <CardDescription>
          {portfolioNotice} Tối đa {MAX_ITEMS} ảnh.
        </CardDescription>
      </CardHeader>
      <CardContent className="grid gap-4">
        <AccountFeedback message={message} />
        {!items.length && !adding && (
          <p className="text-sm text-muted-foreground">Bạn chưa đăng ảnh công việc.</p>
        )}
        {adding ? (
          <div className="rounded-xl border p-4">
            <PortfolioForm
              pending={add.isPending}
              error={add.error}
              onCancel={close}
              onSave={(data, photo) => {
                if (photo)
                  add.mutate(
                    { ...data, photo },
                    {
                      onSuccess: () => {
                        close();
                        setMessage('Đã thêm ảnh công việc.');
                      },
                    },
                  );
              }}
            />
          </div>
        ) : (
          <Button
            variant="outline"
            className="justify-self-start"
            disabled={items.length >= MAX_ITEMS || editing !== undefined}
            onClick={() => {
              setMessage('');
              setAdding(true);
            }}
          >
            <Plus aria-hidden="true" /> Thêm ảnh công việc
          </Button>
        )}
        {items.length > 0 && (
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {items.map((item) => (
              <li key={item.id} className="grid content-start gap-3 rounded-xl border p-3">
                <WorkerPhoto
                  queryKey={['worker-portfolio-photo', item.id]}
                  load={() => workerProfileApi.portfolioPhoto(item.id)}
                  alt={item.title || 'Ảnh công việc đã hoàn thành'}
                />
                {editing === item.id ? (
                  <PortfolioForm
                    item={item}
                    error={edit.error}
                    pending={edit.isPending}
                    onCancel={close}
                    onSave={(data) =>
                      edit.mutate(
                        { ...data, id: item.id },
                        {
                          onSuccess: () => {
                            close();
                            setMessage('Đã cập nhật ảnh công việc.');
                          },
                        },
                      )
                    }
                  />
                ) : (
                  <>
                    {item.title && <h3 className="font-semibold break-words">{item.title}</h3>}
                    {item.description && (
                      <p className="text-sm break-words whitespace-pre-line text-muted-foreground">
                        {item.description}
                      </p>
                    )}
                    <div className="flex flex-wrap gap-2">
                      <Button
                        variant="outline"
                        disabled={adding || editing !== undefined}
                        onClick={() => {
                          setMessage('');
                          setEditing(item.id);
                        }}
                      >
                        <Pencil aria-hidden="true" /> Sửa
                      </Button>
                      <Button
                        variant="ghost"
                        disabled={adding || editing !== undefined}
                        onClick={() => {
                          remove.reset();
                          setMessage('');
                          setDeleting(item);
                        }}
                      >
                        <Trash2 aria-hidden="true" /> Xóa
                      </Button>
                    </div>
                  </>
                )}
              </li>
            ))}
          </ul>
        )}
        {deleting && (
          <ConfirmDialog
            title="Xóa ảnh công việc?"
            detail="Ảnh và nội dung đi kèm sẽ được gỡ khỏi hồ sơ của bạn."
            action="Xóa ảnh"
            pending={remove.isPending}
            error={remove.error}
            onCancel={() => setDeleting(undefined)}
            onConfirm={() =>
              remove.mutate(deleting.id, {
                onSuccess: () => {
                  setDeleting(undefined);
                  setMessage('Đã xóa ảnh công việc.');
                },
              })
            }
          />
        )}
      </CardContent>
    </Card>
  );
}
