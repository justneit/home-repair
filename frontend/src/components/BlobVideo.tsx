import { useEffect, useRef } from 'react';

/** Plays a Blob/File through an object URL that is revoked on change or unmount. */
export function BlobVideo({
  blob,
  label,
  className,
}: {
  blob: Blob;
  label: string;
  className?: string;
}) {
  const ref = useRef<HTMLVideoElement>(null);

  useEffect(() => {
    const video = ref.current;
    if (!video || typeof URL.createObjectURL !== 'function') return;
    const url = URL.createObjectURL(blob);
    video.src = url;
    return () => URL.revokeObjectURL(url);
  }, [blob]);

  return <video ref={ref} aria-label={label} controls playsInline muted className={className} />;
}
