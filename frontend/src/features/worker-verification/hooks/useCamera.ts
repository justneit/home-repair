import { useEffect, useRef, useState } from 'react';
import { MAX_FILE_BYTES } from '@/features/worker-verification/schemas/worker-schemas';

const JPEG_QUALITY = 0.92;

/** Phones cannot show two cameras at once, so opening one closes the other. */
let closeActiveCamera: (() => void) | null = null;

function cameraProblem(error: unknown): string {
  const name = error instanceof DOMException ? error.name : '';
  if (name === 'NotAllowedError') {
    return 'Bạn chưa cho phép dùng camera. Hãy cấp quyền camera cho trang này rồi thử lại.';
  }
  if (name === 'NotFoundError') {
    return 'Không tìm thấy camera. Hãy dùng điện thoại hoặc máy tính có camera.';
  }
  if (name === 'NotReadableError') {
    return 'Camera đang được ứng dụng khác sử dụng. Hãy đóng ứng dụng đó rồi thử lại.';
  }
  return 'Không mở được camera. Vui lòng thử lại.';
}

/**
 * Takes a JPEG photo with the camera. Render a `<video>` with `previewRef` at all times and show it
 * while `phase` is `ready`. The camera is turned off after the photo and when the field is removed.
 */
export function useCamera({
  facing,
  fileName,
  onPhoto,
}: {
  /** `user` for selfies, `environment` for the rear camera of a phone. */
  facing: 'user' | 'environment';
  fileName: string;
  onPhoto: (file: File) => void;
}) {
  const [phase, setPhase] = useState<'idle' | 'starting' | 'ready'>('idle');
  const [problem, setProblem] = useState<string>();
  const previewRef = useRef<HTMLVideoElement>(null);
  const streamRef = useRef<MediaStream | null>(null);
  /** Identifies the latest open request; a camera that starts after closing is turned off again. */
  const requestRef = useRef(0);
  const closeRef = useRef<(() => void) | null>(null);

  const stop = () => {
    requestRef.current += 1;
    streamRef.current?.getTracks().forEach((track) => track.stop());
    streamRef.current = null;
    if (closeActiveCamera === closeRef.current) closeActiveCamera = null;
  };

  const close = () => {
    stop();
    setProblem(undefined);
    setPhase('idle');
  };

  useEffect(() => stop, []);

  const open = async () => {
    setProblem(undefined);
    if (!navigator.mediaDevices?.getUserMedia) {
      setProblem('Trình duyệt này không dùng được camera. Hãy dùng Chrome, Edge hoặc Safari mới.');
      return;
    }
    closeActiveCamera?.();
    closeRef.current = close;
    closeActiveCamera = close;
    requestRef.current += 1;
    const request = requestRef.current;
    setPhase('starting');
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: false,
        video: { facingMode: facing, width: { ideal: 1920 }, height: { ideal: 1080 } },
      });
      if (request !== requestRef.current) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }
      streamRef.current = stream;
      if (previewRef.current) previewRef.current.srcObject = stream;
      setPhase('ready');
    } catch (failure) {
      if (request !== requestRef.current) return;
      stop();
      setProblem(cameraProblem(failure));
      setPhase('idle');
    }
  };

  const takePhoto = () => {
    const preview = previewRef.current;
    if (!preview?.videoWidth) {
      setProblem('Camera chưa sẵn sàng. Vui lòng đợi thấy hình rồi chụp lại.');
      return;
    }
    const request = requestRef.current;
    const canvas = document.createElement('canvas');
    canvas.width = preview.videoWidth;
    canvas.height = preview.videoHeight;
    canvas.getContext('2d')?.drawImage(preview, 0, 0);
    canvas.toBlob(
      (blob) => {
        if (request !== requestRef.current) return;
        if (!blob || blob.size > MAX_FILE_BYTES) {
          setProblem('Không chụp được ảnh. Vui lòng thử lại.');
          return;
        }
        close();
        onPhoto(new File([blob], fileName, { type: 'image/jpeg' }));
      },
      'image/jpeg',
      JPEG_QUALITY,
    );
  };

  return { phase, problem, previewRef, open, close, takePhoto };
}
