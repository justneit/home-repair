import { Camera, RotateCcw } from 'lucide-react';
import { BlobImage } from '@/components/BlobImage';
import { Button } from '@/components/ui/button';
import { useCamera } from '@/features/worker-verification/hooks/useCamera';

/**
 * Takes a face photo with the camera. There is deliberately no file picker; whether the photo
 * shows a real person is decided by the server-side check, not here.
 */
export function FacePhotoField({
  value,
  onChange,
  error,
  kept = false,
}: {
  value: File | null;
  onChange: (file: File | null) => void;
  error?: string;
  /** The photo of the previous application is kept when no new one is taken. */
  kept?: boolean;
}) {
  // Only the preview is mirrored; the photo shows the face as others see it.
  const { phase, problem, previewRef, open, takePhoto } = useCamera({
    facing: 'user',
    fileName: 'khuon-mat.jpg',
    onPhoto: onChange,
  });
  const message = problem ?? error;

  return (
    <div
      role="group"
      aria-labelledby="facePhoto-label"
      aria-describedby={message ? 'facePhoto-hint facePhoto-error' : 'facePhoto-hint'}
      className="grid gap-2"
    >
      <p id="facePhoto-label" className="text-sm font-medium">
        Ảnh khuôn mặt chụp trực tiếp
      </p>
      <p id="facePhoto-hint" className="text-xs text-muted-foreground">
        Chụp bằng camera: nhìn thẳng, mở mắt, đưa mặt gần camera, đủ sáng, không đeo khẩu trang hay
        kính râm, chỉ có một mình bạn trong ảnh.
      </p>
      <div
        className={
          'grid gap-4 rounded-xl border border-dashed bg-card p-4 ' +
          (message ? 'border-destructive' : 'border-input')
        }
      >
        <video
          ref={previewRef}
          autoPlay
          muted
          playsInline
          aria-label="Hình ảnh từ camera"
          className={
            phase === 'ready'
              ? 'aspect-video w-full max-w-lg -scale-x-100 rounded-lg bg-muted object-contain'
              : 'hidden'
          }
        />
        {phase === 'idle' && value && (
          <BlobImage
            blob={value}
            alt="Ảnh khuôn mặt đã chụp"
            className="aspect-video w-full max-w-lg rounded-lg bg-muted object-contain"
          />
        )}
        {phase === 'idle' && !value && kept && (
          <p className="text-sm text-muted-foreground">Giữ ảnh đã gửi trước đó</p>
        )}
        {phase === 'ready' ? (
          <Button type="button" className="w-fit" onClick={takePhoto}>
            <Camera aria-hidden="true" />
            Chụp ảnh
          </Button>
        ) : (
          <Button
            type="button"
            variant="outline"
            className="w-fit"
            onClick={open}
            disabled={phase === 'starting'}
          >
            {value ? <RotateCcw aria-hidden="true" /> : <Camera aria-hidden="true" />}
            {phase === 'starting' ? 'Đang mở camera...' : value ? 'Chụp lại' : 'Mở camera'}
          </Button>
        )}
      </div>
      {message && (
        <p id="facePhoto-error" role="alert" className="text-sm text-destructive">
          {message}
        </p>
      )}
    </div>
  );
}
