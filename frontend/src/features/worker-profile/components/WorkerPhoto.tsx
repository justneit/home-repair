import { skipToken, useQuery, type QueryKey } from '@tanstack/react-query';
import { Image, UserRound } from 'lucide-react';
import { BlobImage } from '@/components/BlobImage';
import { cn } from '@/lib/utils';

export function WorkerPhoto({
  queryKey,
  load,
  alt,
  avatar = false,
  className,
}: {
  queryKey: QueryKey;
  load?: () => Promise<Blob>;
  alt: string;
  avatar?: boolean;
  className?: string;
}) {
  const query = useQuery({
    queryKey,
    queryFn: load ?? skipToken,
    retry: false,
  });
  const Icon = avatar ? UserRound : Image;
  return (
    <div
      className={cn(
        'grid shrink-0 place-items-center overflow-hidden border bg-secondary',
        avatar ? 'size-24 rounded-full sm:size-28' : 'aspect-[4/3] rounded-xl',
        className,
      )}
      aria-busy={Boolean(load) && query.isPending}
    >
      {load && query.data && !query.isError ? (
        <BlobImage blob={query.data} alt={alt} className="size-full object-cover" />
      ) : (
        <span
          role="img"
          aria-label={query.isError ? 'Không tải được ảnh' : alt}
          className="text-primary"
        >
          <Icon className="size-7" aria-hidden="true" />
        </span>
      )}
    </div>
  );
}
