import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react';
import { ProtectedDocument } from '@/features/worker-verification/components/ProtectedDocument';

describe('ProtectedDocument', () => {
  const proto = HTMLDialogElement.prototype;
  const { showModal, close } = proto;

  // jsdom does not implement modal dialogs.
  beforeEach(() => {
    proto.showModal = function () {
      this.open = true;
    };
    proto.close = function () {
      this.open = false;
      this.dispatchEvent(new Event('close'));
    };
  });
  afterEach(() => {
    proto.showModal = showModal;
    proto.close = close;
    vi.restoreAllMocks();
  });

  it('enlarges an image on the page and closes it again', async () => {
    const newTab = vi.spyOn(window, 'open').mockReturnValue(null);
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ProtectedDocument
          document={{
            id: 1,
            type: 'ID_CARD_FRONT',
            contentType: 'image/jpeg',
            sizeBytes: 1000,
            originalFilename: 'a.jpg',
          }}
          loader={{ scope: 'admin', load: () => Promise.resolve(new Blob(['x'])) }}
        />
      </QueryClientProvider>,
    );
    const thumbnail = await screen.findByRole('button', { name: 'Phóng to CCCD mặt trước' });

    fireEvent.click(thumbnail);
    const dialog = screen.getByRole('dialog', { name: 'CCCD mặt trước' });
    fireEvent.click(dialog.querySelector('img')!);
    expect(dialog).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Đóng' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(newTab).not.toHaveBeenCalled();
  });
});
