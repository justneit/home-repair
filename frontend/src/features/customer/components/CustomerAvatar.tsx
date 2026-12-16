import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { BlobImage } from '@/components/BlobImage';
import { customerApi, customerPhotoPath } from '@/features/customer/api/customer-api';
import { cn } from '@/lib/utils';

export function CustomerAvatar({
  url,
  name,
  preview,
  className,
  decorative = false,
}: {
  url?: string | null;
  name: string;
  preview?: File | null;
  className?: string;
  decorative?: boolean;
}) {
  const words = name.trim().split(/\s+/u);
  const initials =
    [words[0], words.length > 1 ? words.at(-1) : '']
      .map((word) => Array.from(word ?? '')[0] ?? '')
      .join('')
      .toLocaleUpperCase('vi') || '?';
  const version = url?.startsWith(customerPhotoPath + '?v=')
    ? url.slice(customerPhotoPath.length + 3)
    : null;
  const photo = useQuery({
    queryKey: ['customer', 'photo', version],
    queryFn: ({ signal }) => customerApi.readPhoto(version!, signal),
    enabled: Boolean(version) && !preview,
    staleTime: Infinity,
    retry: false,
  });
  const [failed, setFailed] = useState(false);
  const blob = preview ?? photo.data;
  const alt = decorative ? '' : preview ? 'Xem trước ảnh đại diện' : 'Ảnh đại diện';
  return (
    <span
      aria-hidden={decorative || undefined}
      className={cn(
        'grid shrink-0 place-items-center overflow-hidden rounded-full bg-secondary font-semibold text-foreground',
        className,
      )}
    >
      {blob ? (
        <BlobImage blob={blob} alt={alt} className="size-full object-cover" />
      ) : url && !version && !failed ? (
        <img
          src={url}
          alt={alt}
          className="size-full object-cover"
          onError={() => setFailed(true)}
        />
      ) : (
        initials
      )}
    </span>
  );
}
