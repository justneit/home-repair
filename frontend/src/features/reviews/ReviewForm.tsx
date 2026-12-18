import { Star } from 'lucide-react';
import { useState } from 'react';
import { BlobImage } from '@/components/BlobImage';
import { Button } from '@/components/ui/button';
import { Textarea } from '@/components/ui/textarea';
import { Input } from '@/components/ui/input';
import { bookingPath, labels, message, useReviewAction, type Review, type Tag } from './api';

export function ReviewForm({
  booking,
  review,
  close,
  done,
}: {
  booking: number;
  review?: Review;
  close?: () => void;
  done: () => void;
}) {
  const [rating, setRating] = useState(review?.rating ?? 0);
  const [files, setFiles] = useState<File[]>([]);
  const action = useReviewAction();
  const invalid =
    files.length > 4 ||
    files.some(
      (file) => file.size > 5 * 1024 * 1024 || !['image/jpeg', 'image/png'].includes(file.type),
    );
  return (
    <form
      className="grid gap-4"
      onSubmit={(event) => {
        event.preventDefault();
        const form = new FormData(event.currentTarget);
        const data = new FormData();
        data.append(
          'draft',
          new Blob(
            [
              JSON.stringify({
                rating,
                feedback: form.get('feedback'),
                tags: form.getAll('tags'),
                revision: review?.revision ?? 0,
                replacePhotos: form.has('remove') || files.length > 0,
              }),
            ],
            { type: 'application/json' },
          ),
        );
        files.forEach((file) => data.append('photos', file));
        action.mutate(
          { url: bookingPath(booking), method: review ? 'put' : 'post', data },
          { onSuccess: done },
        );
      }}
    >
      <fieldset>
        <legend className="font-semibold">Bạn hài lòng ở mức nào?</legend>
        <div className="flex flex-wrap items-center">
          {[1, 2, 3, 4, 5].map((n) => (
            <label
              key={n}
              className="grid size-11 cursor-pointer place-items-center rounded-lg has-focus-visible:ring-2 has-focus-visible:ring-ring"
            >
              <input
                type="radio"
                className="sr-only"
                required
                aria-label={n + ' sao'}
                name="rating"
                checked={n === rating}
                onChange={() => setRating(n)}
              />
              <Star
                aria-hidden
                className={
                  'size-8 ' +
                  (n <= rating ? 'fill-current text-warning-strong' : 'text-muted-foreground')
                }
              />
            </label>
          ))}
          <span className="text-sm font-semibold" aria-live="polite">
            {
              [
                '',
                'Rất không hài lòng',
                'Không hài lòng',
                'Bình thường',
                'Hài lòng',
                'Rất hài lòng',
              ][rating]
            }
          </span>
        </div>
      </fieldset>
      <fieldset>
        <legend className="mb-2 text-sm font-semibold">Điểm bạn thích (không bắt buộc)</legend>
        <div className="flex flex-wrap gap-2">
          {(Object.keys(labels) as Tag[]).map((tag) => (
            <label
              key={tag}
              className="cursor-pointer rounded-full border px-4 py-2.5 text-sm font-semibold has-checked:border-primary has-checked:bg-highlight has-checked:text-highlight-foreground has-focus-visible:ring-2 has-focus-visible:ring-ring"
            >
              <input
                className="sr-only"
                type="checkbox"
                name="tags"
                value={tag}
                defaultChecked={review?.tags.includes(tag)}
              />
              {labels[tag]}
            </label>
          ))}
        </div>
      </fieldset>
      <label className="grid gap-2 text-sm font-semibold">
        Nhận xét (không bắt buộc)
        <Textarea
          name="feedback"
          maxLength={1500}
          defaultValue={review?.feedback}
          placeholder="Chia sẻ trải nghiệm của bạn về công việc đã làm…"
        />
      </label>
      <label className="grid gap-2 text-sm font-semibold">
        Ảnh công việc · Tối đa 4 ảnh JPG, PNG, mỗi ảnh 5 MB
        <Input
          type="file"
          multiple
          accept="image/jpeg,image/png"
          onChange={(e) => setFiles(Array.from(e.target.files ?? []))}
        />
      </label>
      {invalid ? (
        <p role="alert" className="text-destructive-strong">
          Ảnh vượt giới hạn hoặc sai định dạng.
        </p>
      ) : (
        files.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {files.map((file, index) => (
              <BlobImage
                key={index}
                blob={file}
                className="size-20 rounded-xl object-cover"
                alt={'Xem trước ảnh ' + (index + 1)}
              />
            ))}
          </div>
        )
      )}
      {!!review?.photos.length && (
        <label className="text-sm">
          <input type="checkbox" name="remove" /> Xóa tất cả ảnh cũ. Khi chọn ảnh mới, toàn bộ ảnh
          cũ sẽ được thay thế.
        </label>
      )}
      <p className="text-sm text-muted-foreground">
        Đánh giá và ảnh sẽ hiển thị công khai với tên đã che. Không đăng thông tin liên hệ, địa chỉ,
        chứng từ hoặc hình ảnh riêng tư. Bạn có thể sửa trong 7 ngày kể từ lần gửi đầu tiên.
      </p>
      {action.error && (
        <p role="alert" className="text-destructive-strong">
          {message(action.error)}
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="highlight" disabled={invalid || !rating || action.isPending}>
          {action.isPending ? 'Đang gửi…' : review ? 'Lưu thay đổi' : 'Gửi đánh giá'}
        </Button>
        {close && (
          <Button type="button" variant="outline" onClick={close}>
            Hủy
          </Button>
        )}
      </div>
    </form>
  );
}
