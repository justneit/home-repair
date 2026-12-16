import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useState } from 'react';
import { AddressPinPicker } from './AddressPinPicker';
import type { Coordinates } from './location';
import { geocodingAvailable, lookupPlace, placeDetails, searchPlaces } from './geocoding';

vi.mock('./MapPanel', () => ({ MapPanel: () => <div>Vùng bản đồ</div> }));
vi.mock('./geocoding', () => ({
  geocodingAvailable: vi.fn(() => Promise.resolve(true)),
  lookupPlace: vi.fn(),
  placeDetails: vi.fn(),
  searchPlaces: vi.fn(),
}));

const point = { latitude: 21.031, longitude: 105.849 };

function Picker({ onChange }: { onChange: (point: Coordinates | null) => void }) {
  const [pin, setPin] = useState<Coordinates | null>(null);
  return (
    <AddressPinPicker
      addressText="10 Phố Huế, Hà Nội"
      point={pin}
      onChange={(selected) => {
        setPin(selected);
        onChange(selected);
      }}
    />
  );
}

afterEach(() => {
  Reflect.deleteProperty(navigator, 'geolocation');
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.clearAllMocks();
});

it('only geocodes on submit, selects a result, and supports explicit reverse lookup', async () => {
  let now = 0;
  vi.spyOn(performance, 'now').mockImplementation(() => now);
  vi.mocked(searchPlaces).mockResolvedValue([
    { id: 'p1', title: '10 Phố Huế', subtitle: 'Hà Nội', description: '10 Phố Huế, Hà Nội' },
  ]);
  vi.mocked(placeDetails).mockResolvedValue({ point, name: '10 Phố Huế, Hai Bà Trưng, Hà Nội' });
  vi.mocked(lookupPlace).mockResolvedValue('Phố Huế, Hà Nội');
  const onChange = vi.fn();
  render(<Picker onChange={onChange} />);
  fireEvent.click(screen.getByRole('button', { name: 'Mở bản đồ' }));
  const input = await screen.findByRole('textbox', { name: 'Tìm địa chỉ trên bản đồ' });
  fireEvent.change(input, { target: { value: 'Phố Huế' } });
  expect(searchPlaces).not.toHaveBeenCalled();
  fireEvent.keyDown(input, { key: 'Enter' });
  expect(searchPlaces).toHaveBeenCalledWith('Phố Huế', null, expect.any(AbortSignal));
  fireEvent.click(await screen.findByRole('button', { name: '10 Phố Huế, Hà Nội' }));
  await waitFor(() => expect(onChange).toHaveBeenCalledWith(point));
  expect(placeDetails).toHaveBeenCalledWith('p1', expect.any(AbortSignal));
  expect(screen.getByRole('status')).toHaveTextContent('10 Phố Huế, Hai Bà Trưng, Hà Nội');
  expect(lookupPlace).not.toHaveBeenCalled();
  now += 1_100;
  fireEvent.click(screen.getByRole('button', { name: 'Tra địa chỉ của ghim' }));
  expect(await screen.findByText('Phố Huế, Hà Nội')).toBeVisible();
  expect(lookupPlace).toHaveBeenCalledWith(point, expect.any(AbortSignal));
});

it('shows GPS permission and geocoder failures without changing the saved pin', async () => {
  const onChange = vi.fn();
  let deny: PositionErrorCallback | undefined;
  vi.stubGlobal('isSecureContext', true);
  Object.defineProperty(navigator, 'geolocation', {
    configurable: true,
    value: {
      getCurrentPosition: (_success: PositionCallback, error: PositionErrorCallback) => {
        deny = error;
      },
    },
  });
  vi.mocked(searchPlaces).mockRejectedValue(new Error('network error'));
  render(<Picker onChange={onChange} />);
  fireEvent.click(screen.getByRole('button', { name: 'Mở bản đồ' }));
  fireEvent.click(screen.getByRole('button', { name: 'Vị trí của tôi' }));
  act(() => deny?.({ code: 1 } as GeolocationPositionError));
  expect(screen.getByRole('status')).toHaveTextContent('Bạn chưa cấp quyền vị trí');
  fireEvent.click(await screen.findByRole('button', { name: 'Tìm' }));
  await waitFor(() =>
    expect(screen.getByRole('status')).toHaveTextContent('Chưa tra cứu được địa chỉ'),
  );
  expect(onChange).not.toHaveBeenCalled();
});

it('hides address search when the server has no geocoding key but keeps manual pinning', async () => {
  vi.mocked(geocodingAvailable).mockResolvedValueOnce(false);
  render(<Picker onChange={vi.fn()} />);
  fireEvent.click(screen.getByRole('button', { name: 'Mở bản đồ' }));
  expect(await screen.findByText('Chưa có dịch vụ tra cứu địa chỉ trên bản đồ.')).toBeVisible();
  expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Vị trí của tôi' })).toBeEnabled();
});
