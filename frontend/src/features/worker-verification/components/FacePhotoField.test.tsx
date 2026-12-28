import { act, fireEvent, render, screen } from '@testing-library/react';
import { FacePhotoField } from '@/features/worker-verification/components/FacePhotoField';

const stopTrack = vi.fn();
const getUserMedia = vi.fn();

function setVideoWidth(width: number) {
  Object.defineProperty(screen.getByLabelText('Hình ảnh từ camera'), 'videoWidth', {
    configurable: true,
    value: width,
  });
}

describe('FacePhotoField', () => {
  beforeEach(() => {
    stopTrack.mockReset();
    getUserMedia.mockReset().mockResolvedValue({ getTracks: () => [{ stop: stopTrack }] });
    Object.defineProperty(navigator, 'mediaDevices', {
      configurable: true,
      value: { getUserMedia },
    });
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);
    vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation((done, type) =>
      done(new Blob(['pixels'], { type })),
    );
  });
  afterEach(() => {
    vi.restoreAllMocks();
    Reflect.deleteProperty(navigator, 'mediaDevices');
  });

  const openCamera = () =>
    act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Mở camera' }));
    });

  it('takes a photo, returns a JPEG file and turns the camera off', async () => {
    const onChange = vi.fn();
    render(<FacePhotoField value={null} onChange={onChange} />);
    await openCamera();
    setVideoWidth(1280);
    fireEvent.click(screen.getByRole('button', { name: 'Chụp ảnh' }));

    const file = onChange.mock.calls[0][0] as File;
    expect(file.name).toBe('khuon-mat.jpg');
    expect(file.type).toBe('image/jpeg');
    expect(stopTrack).toHaveBeenCalled();
  });

  it('does not take an empty photo before the camera shows a picture', async () => {
    const onChange = vi.fn();
    render(<FacePhotoField value={null} onChange={onChange} />);
    await openCamera();
    setVideoWidth(0);
    fireEvent.click(screen.getByRole('button', { name: 'Chụp ảnh' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Camera chưa sẵn sàng');
    expect(onChange).not.toHaveBeenCalled();
  });

  it('turns the camera off when leaving', async () => {
    const { unmount } = render(<FacePhotoField value={null} onChange={vi.fn()} />);
    await openCamera();
    unmount();
    expect(stopTrack).toHaveBeenCalled();
  });

  it('explains a denied camera permission', async () => {
    getUserMedia.mockRejectedValue(new DOMException('denied', 'NotAllowedError'));
    render(<FacePhotoField value={null} onChange={vi.fn()} />);
    await openCamera();
    expect(screen.getByRole('alert')).toHaveTextContent('Bạn chưa cho phép dùng camera');
    expect(screen.getByRole('button', { name: 'Mở camera' })).toBeEnabled();
  });
});
