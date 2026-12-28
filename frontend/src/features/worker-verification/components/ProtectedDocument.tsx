import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { AlertCircle, ExternalLink, FileText, Loader2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { BlobImage } from '@/components/BlobImage';
import { BlobVideo } from '@/components/BlobVideo';
import { ImageDialog } from '@/components/ImageDialog';
import { DOCUMENT_LABEL, formatFileSize } from '@/features/worker-verification/lib/labels';
import type { VerificationDocument } from '@/features/worker-verification/types/verification';

export type DocumentLoader = {
  scope: 'mine' | 'admin';
  load: (documentId: number) => Promise<Blob>;
};

/**
 * Loads a private document with the bearer token and shows it from memory. Documents have no
 * public URL, so they can only be fetched by their owner or an administrator.
 */
export function ProtectedDocument({
  document,
  loader,
}: {
  document: VerificationDocument;
  loader: DocumentLoader;
}) {
  const [enlarged, setEnlarged] = useState(false);
  const query = useQuery({
    queryKey: ['worker-document', loader.scope, document.id],
    queryFn: () => loader.load(document.id),
    staleTime: Infinity,
    gcTime: 5 * 60_000,
  });
  const label = DOCUMENT_LABEL[document.type];
  const isImage = document.contentType.startsWith('image/');

  const isVideo = document.contentType.startsWith('video/');

  const openInNewTab = () => {
    if (!query.data || typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(query.data);
    window.open(url, '_blank', 'noopener,noreferrer');
    setTimeout(() => URL.revokeObjectURL(url), 60_000);
  };

  return (
    <figure className="grid min-w-0 grid-cols-1 content-start gap-2">
      <div className="relative grid aspect-[4/3] place-items-center overflow-hidden rounded-xl border bg-muted">
        {query.isPending && (
          <Loader2 className="size-6 animate-spin text-muted-foreground" aria-label="Đang tải" />
        )}
        {query.isError && (
          <p className="flex items-center gap-2 p-3 text-sm text-destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            Không tải được tệp
          </p>
        )}
        {query.data &&
          (isImage ? (
            <button
              type="button"
              onClick={() => setEnlarged(true)}
              className="absolute inset-0 cursor-zoom-in rounded-xl outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40 focus-visible:ring-inset"
              aria-label={`Phóng to ${label}`}
            >
              <BlobImage blob={query.data} alt={label} className="size-full object-contain" />
            </button>
          ) : isVideo ? (
            <BlobVideo
              blob={query.data}
              label={label}
              className="absolute inset-0 size-full object-contain"
            />
          ) : (
            <div className="grid justify-items-center gap-2 p-3 text-center">
              <FileText className="size-8 text-muted-foreground" aria-hidden="true" />
              <Button type="button" size="sm" variant="outline" onClick={openInNewTab}>
                <ExternalLink aria-hidden="true" />
                Mở tệp PDF
              </Button>
            </div>
          ))}
      </div>
      {enlarged && query.data && (
        <ImageDialog blob={query.data} label={label} onClose={() => setEnlarged(false)} />
      )}
      <figcaption className="text-sm">
        <span className="font-medium">{label}</span>
        <span
          className="block truncate text-xs text-muted-foreground"
          title={document.originalFilename}
        >
          {document.originalFilename} · {formatFileSize(document.sizeBytes)}
        </span>
      </figcaption>
    </figure>
  );
}
