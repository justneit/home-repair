import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { customerApi, type Address } from '@/features/customer/api/customer-api';
import { CustomerAddressForm } from '@/features/customer/components/CustomerAddressForm';

vi.mock('@/features/maps/MapPanel', () => ({
  MapPanel: ({ onPick }: { onPick: (point: { latitude: number; longitude: number }) => void }) => (
    <button type="button" onClick={() => onPick({ latitude: 21.031, longitude: 105.849 })}>
      Đặt ghim ở tâm
    </button>
  ),
}));

describe('customer address suggestions', () => {
  afterEach(() => vi.restoreAllMocks());

  it('saves a selected pin with the existing structured address and arrival notes', async () => {
    const saved: Address = {
      id: 4,
      label: 'HOME',
      contactName: 'Nguyễn Minh Anh',
      contactPhone: '0901234567',
      provinceName: 'Thành phố Hà Nội',
      provinceCode: '01',
      wardCode: '00004',
      wardName: 'Phường Ba Đình',
      streetAddress: '10 Phố Huế',
      notes: 'Vào cổng bên',
      isDefault: true,
    };
    vi.spyOn(customerApi, 'provinces').mockResolvedValue([
      { code: '01', name: saved.provinceName },
    ]);
    vi.spyOn(customerApi, 'wards').mockResolvedValue([{ code: '00004', name: saved.wardName }]);
    const save = vi.spyOn(customerApi, 'saveAddress').mockResolvedValue(saved);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <CustomerAddressForm
          address={saved}
          contact={{ fullName: saved.contactName, phoneNumber: saved.contactPhone }}
          onSaved={vi.fn()}
          onCancel={vi.fn()}
        />
      </QueryClientProvider>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Mở bản đồ' }));
    fireEvent.click(screen.getByRole('button', { name: 'Đặt ghim ở tâm' }));
    const submit = screen.getByRole('button', { name: 'Lưu địa chỉ' });
    await waitFor(() => expect(submit).toBeEnabled());
    fireEvent.click(submit);
    await waitFor(() =>
      expect(save).toHaveBeenCalledWith({
        id: 4,
        values: expect.objectContaining({
          provinceCode: '01',
          wardCode: '00004',
          streetAddress: saved.streetAddress,
          notes: saved.notes,
          latitude: 21.031,
          longitude: 105.849,
        }),
      }),
    );
  });

  it('searches locations by unaccented names and keeps the house number when choosing a street', async () => {
    vi.spyOn(customerApi, 'provinces').mockResolvedValue([
      { code: '01', name: 'Thành phố Hà Nội' },
      { code: '48', name: 'Thành phố Đà Nẵng' },
    ]);
    const wards = vi
      .spyOn(customerApi, 'wards')
      .mockResolvedValue([{ code: '20200', name: 'Phường Hòa Khánh' }]);
    const streets = vi
      .spyOn(customerApi, 'streets')
      .mockResolvedValue(['Kiệt 341 Tôn Đức Thắng', 'Đường Tôn Đức Thắng', 'Đường Hoàng Văn Thái']);
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <CustomerAddressForm
          contact={{ fullName: 'Nguyễn Minh Anh', phoneNumber: '0901234567' }}
          onSaved={vi.fn()}
          onCancel={vi.fn()}
        />
      </QueryClientProvider>,
    );

    const province = await screen.findByRole('combobox', { name: 'Tỉnh hoặc thành phố' });
    const ward = screen.getByRole('combobox', { name: 'Phường, xã hoặc đặc khu' });
    expect(ward).toBeDisabled();
    await waitFor(() => expect(province).toBeEnabled());
    fireEvent.focus(province);
    fireEvent.change(province, { target: { value: 'da nang' } });
    expect(within(screen.getByRole('listbox')).getAllByRole('option')).toHaveLength(1);
    fireEvent.keyDown(province, { key: 'ArrowDown' });
    fireEvent.keyDown(province, { key: 'Enter' });
    expect(province).toHaveValue('Thành phố Đà Nẵng');
    expect(wards).toHaveBeenCalledWith('48');

    await waitFor(() => expect(ward).toBeEnabled());
    fireEvent.focus(ward);
    fireEvent.change(ward, { target: { value: 'hoa khanh' } });
    fireEvent.click(screen.getByRole('option', { name: 'Phường Hòa Khánh' }));
    expect(ward).toHaveValue('Phường Hòa Khánh');
    expect(streets).toHaveBeenCalledWith('48', '20200', expect.any(AbortSignal));

    const street = screen.getByRole('combobox', { name: 'Địa chỉ cụ thể' });
    fireEvent.focus(street);
    fireEvent.change(street, { target: { value: '382/4 ton duc' } });
    await screen.findByRole('option', { name: 'Đường Tôn Đức Thắng' });
    const suggestions = within(screen.getByRole('listbox')).getAllByRole('option');
    expect(suggestions[0]).toHaveTextContent('Đường Tôn Đức Thắng');
    fireEvent.keyDown(street, { key: 'ArrowDown' });
    fireEvent.keyDown(street, { key: 'Enter' });
    expect(street).toHaveValue('382/4 Đường Tôn Đức Thắng');

    fireEvent.focus(province);
    fireEvent.change(province, { target: { value: 'ha noi' } });
    fireEvent.click(screen.getByRole('option', { name: 'Thành phố Hà Nội' }));
    expect(ward).toHaveValue('');
    expect(streets).toHaveBeenCalledTimes(1);
  });
});
