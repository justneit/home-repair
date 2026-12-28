import { act, fireEvent, render, screen } from '@testing-library/react';
import { FileField } from '@/features/worker-verification/components/FileField';

const getUserMedia = vi.fn();

describe('FileField camera', () => {
  beforeEach(() => {
    getUserMedia.mockReset();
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

  /** Returns the stop function of the camera that is opened next. */
  const nextCamera = () => {
    const stop = vi.fn();
    getUserMedia.mockResolvedValueOnce({ getTracks: () => [{ stop }] });
    return stop;
  };
  const field = (label: string, onChange = vi.fn()) => (
    <FileField id={label} label={label} value={null} onChange={onChange} cameraFileName="a.jpg" />
  );
  const open = (label: string) =>
    act(async () => {
      fireEvent.click(screen.getByRole('button', { name: `Chụp ${label} bằng camera` }));
    });

  it('takes a photo with the rear camera and turns it off', async () => {
    const stop = nextCamera();
    const onChange = vi.fn();
    render(field('Mặt trước', onChange));
    await open('Mặt trước');
    expect(getUserMedia.mock.calls[0][0].video.facingMode).toBe('environment');
    Object.defineProperty(screen.getByLabelText('Camera chụp Mặt trước'), 'videoWidth', {
      value: 1920,
    });
    fireEvent.click(screen.getByRole('button', { name: 'Chụp' }));

    expect((onChange.mock.calls[0][0] as File).name).toBe('a.jpg');
    expect(stop).toHaveBeenCalled();
  });

  it('cancels without a photo', async () => {
    const stop = nextCamera();
    const onChange = vi.fn();
    render(field('Mặt trước', onChange));
    await open('Mặt trước');
    fireEvent.click(screen.getByRole('button', { name: 'Hủy' }));
    expect(stop).toHaveBeenCalled();
    expect(onChange).not.toHaveBeenCalled();
  });

  it('closes the first camera when another one is opened', async () => {
    const stopFront = nextCamera();
    const stopBack = nextCamera();
    render(
      <>
        {field('Mặt trước')}
        {field('Mặt sau')}
      </>,
    );
    await open('Mặt trước');
    await open('Mặt sau');
    expect(stopFront).toHaveBeenCalled();
    expect(stopBack).not.toHaveBeenCalled();
  });

  it('offers no camera unless asked to', () => {
    render(<FileField id="x" label="Ảnh" value={null} onChange={vi.fn()} />);
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });
});
