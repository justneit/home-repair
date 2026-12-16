import { useQuery } from '@tanstack/react-query';
import { AlertCircle, ExternalLink, FileText, Loader2 } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { BlobImage } from '@/components/BlobImage';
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
  const query = useQuery({
    queryKey: ['worker-document', loader.scope, document.id],
    queryFn: () => loader.load(document.id),
    staleTime: Infinity,
    gcTime: 5 * 60_000,
  });
  const label = DOCUMENT_LABEL[document.type];
  const isImage = document.contentType.startsWith('image/');

  const open = () => {
    if (!query.data || typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(query.data);
    window.open(url, '_blank', 'noopener,noreferrer');
    setTimeout(() => URL.revokeObjectURL(url), 60_000);
  };

  return (
    <figure className="grid gap-2">
      <div className="grid aspect-[4/3] place-items-center overflow-hidden rounded-xl border bg-muted">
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
              onClick={open}
              className="size-full outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40"
              aria-label={`Mở ${label} ở thẻ mới`}
            >
              <BlobImage blob={query.data} alt={label} className="size-full object-contain" />
            </button>
          ) : (
            <div className="grid justify-items-center gap-2 p-3 text-center">
              <FileText className="size-8 text-muted-foreground" aria-hidden="true" />
              <Button type="button" size="sm" variant="outline" onClick={open}>
                <ExternalLink aria-hidden="true" />
                Mở tệp PDF
              </Button>
            </div>
          ))}
      </div>
      <figcaption className="text-sm">
        <span className="font-medium">{label}</span>
        <span className="block truncate text-xs text-muted-foreground">
          {document.originalFilename} · {formatFileSize(document.sizeBytes)}
        </span>
      </figcaption>
    </figure>
  );
}
