import { useEffect, useRef } from 'react';

/**
 * Shows a Blob/File as an image through a short-lived object URL that is revoked on change or
 * unmount. The URL is assigned to the element directly, so no render cycle is needed.
 */
export function BlobImage({
  blob,
  alt,
  className,
}: {
  blob: Blob;
  alt: string;
  className?: string;
}) {
  const ref = useRef<HTMLImageElement>(null);

  useEffect(() => {
    const image = ref.current;
    if (!image || typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(blob);
    image.src = url;
    return () => URL.revokeObjectURL(url);
  }, [blob]);

  return <img ref={ref} alt={alt} className={className} />;
}
