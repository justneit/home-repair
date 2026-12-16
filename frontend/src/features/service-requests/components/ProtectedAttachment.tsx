import { useQuery, type QueryKey } from '@tanstack/react-query';
import { AlertCircle, Loader2 } from 'lucide-react';
import { useEffect, useRef } from 'react';
import { BlobImage } from '@/components/BlobImage';
import {
  serviceRequestKeys,
  serviceRequestsApi,
} from '@/features/service-requests/api/service-requests-api';
import type { RequestAttachment } from '@/features/service-requests/types';

/**
 * Loads a private attachment with the bearer token and shows it from memory. Attachments have no
 * public URL; the owner loads them from the customer API, matching workers pass their own `source`
 * (worker views have no original file name).
 */
export function ProtectedAttachment({
  requestId,
  attachment,
  source,
}: {
  requestId: number;
  attachment: Pick<RequestAttachment, 'id' | 'mediaType'> & { originalFilename?: string };
  source?: { queryKey: QueryKey; load: () => Promise<Blob> };
}) {
  const query = useQuery({
    queryKey: source?.queryKey ?? serviceRequestKeys.attachment(requestId, attachment.id),
    queryFn: source?.load ?? (() => serviceRequestsApi.attachment(requestId, attachment.id)),
    staleTime: Infinity,
    gcTime: 5 * 60_000,
  });
  const isVideo = attachment.mediaType === 'VIDEO';
  const label = attachment.originalFilename ?? `${isVideo ? 'Video' : 'Ảnh'} ${attachment.id}`;

  return (
    <figure className="grid gap-2">
      <div className="grid aspect-[4/3] place-items-center overflow-hidden rounded-xl border bg-muted">
        {query.isPending && (
          <Loader2
            className="size-6 text-muted-foreground motion-safe:animate-spin"
            aria-label="Đang tải tệp"
          />
        )}
        {query.isError && (
          <p className="flex items-center gap-2 p-3 text-sm text-destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            Không tải được tệp
          </p>
        )}
        {query.data &&
          (isVideo ? (
            <BlobVideo blob={query.data} label={label} />
          ) : (
            <BlobImage
              blob={query.data}
              alt={`Ảnh đính kèm: ${label}`}
              className="size-full object-cover"
            />
          ))}
      </div>
      {attachment.originalFilename && (
        <figcaption className="truncate text-xs text-muted-foreground">
          {attachment.originalFilename}
        </figcaption>
      )}
    </figure>
  );
}

function BlobVideo({ blob, label }: { blob: Blob; label: string }) {
  const ref = useRef<HTMLVideoElement>(null);

  useEffect(() => {
    const video = ref.current;
    if (!video || typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(blob);
    video.src = url;
    return () => URL.revokeObjectURL(url);
  }, [blob]);

  return (
    <video
      ref={ref}
      controls
      preload="metadata"
      aria-label={`Video đính kèm: ${label}`}
      className="size-full bg-foreground object-contain"
    />
  );
}
