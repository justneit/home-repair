import { act, renderHook, waitFor } from '@testing-library/react';
import { requestRoute } from './providers';
import { parseRoute, projectOnRoute, routeProgress } from './route';
import { toFix, useNavigation } from './useNavigation';
import { useVietnameseVoice } from './useVietnameseVoice';

vi.mock('./providers', () => ({ requestRoute: vi.fn() }));

// Synthetic OSRM response with a right turn after the first road.
const start = [105.84, 21.03];
const corner = [105.841, 21.03];
const end = [105.841, 21.029];
const geometry = (...points: number[][]) => ({ type: 'LineString', coordinates: points });
const response = {
  code: 'Ok',
  routes: [
    {
      geometry: geometry(start, corner, end),
      legs: [
        {
          steps: [
            {
              name: 'Phố A',
              geometry: geometry(start, corner),
              distance: 104,
              duration: 30,
              maneuver: { type: 'depart' },
            },
            {
              name: 'Phố B',
              geometry: geometry(corner, end),
              distance: 111,
              duration: 40,
              maneuver: { type: 'turn', modifier: 'right' },
            },
            {
              name: '',
              geometry: geometry(end, end),
              distance: 0,
              duration: 0,
              maneuver: { type: 'arrive' },
            },
          ],
        },
      ],
    },
  ],
};
const destination = { latitude: end[1], longitude: end[0] };

function position(
  longitude: number,
  latitude: number,
  { accuracy = 9, speed = 4, heading = 90, timestamp = Date.now() } = {},
) {
  return {
    timestamp,
    coords: {
      accuracy,
      speed,
      heading,
      longitude,
      latitude,
      altitude: null,
      altitudeAccuracy: null,
    },
  } as GeolocationPosition;
}

describe('route progress', () => {
  it('uses routed geometry, instructions, distances, and durations', () => {
    const route = parseRoute(response);
    expect(route.line).toEqual([
      [21.03, 105.84],
      [21.03, 105.841],
      [21.029, 105.841],
    ]);
    const match = projectOnRoute(route, { latitude: 21.03, longitude: 105.8405 })!;
    const first = routeProgress(route, match.along);
    expect(first.next).toBe('Rẽ phải vào Phố B');
    expect(first.toNext).toBeCloseTo(52);
    expect(first.remaining).toBeCloseTo(163);
    expect(first.seconds).toBeCloseTo(55);
    const second = projectOnRoute(route, { latitude: 21.0295, longitude: 105.841 })!;
    expect(routeProgress(route, second.along).next).toBe('Đến điểm hẹn');
    expect(() => parseRoute({ code: 'NoRoute' })).toThrow();
  });

  it('rejects stale or imprecise fixes and drops unreliable heading', () => {
    const now = Date.now();
    expect(toFix(position(105.84, 21.03, { accuracy: 51 }), now)).toBeNull();
    expect(toFix(position(105.84, 21.03, { timestamp: now - 16_000 }), now)).toBeNull();
    expect(toFix(position(105.84, 21.03, { speed: 0 }), now)?.heading).toBeNull();
    expect(toFix(position(105.84, 21.03), now)?.heading).toBe(90);
  });
});

describe('foreground navigation', () => {
  let success: PositionCallback;
  let fail: PositionErrorCallback;
  let now: number;
  let clock: number;
  let hidden: boolean;
  const clearWatch = vi.fn();
  const watchPosition = vi.fn((onFix: PositionCallback, onError: PositionErrorCallback) => {
    success = onFix;
    fail = onError;
    return 17;
  });

  beforeEach(() => {
    vi.clearAllMocks();
    hidden = false;
    now = Date.now();
    clock = 0;
    vi.stubGlobal('isSecureContext', true);
    vi.spyOn(document, 'hidden', 'get').mockImplementation(() => hidden);
    vi.spyOn(performance, 'now').mockImplementation(() => clock);
    vi.spyOn(Date, 'now').mockImplementation(() => now);
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { watchPosition, clearWatch },
    });
    vi.mocked(requestRoute).mockResolvedValue(response);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
    Reflect.deleteProperty(navigator, 'geolocation');
  });

  function move(longitude: number, latitude: number, time = 1_000) {
    clock += time;
    now += time;
    act(() => success(position(longitude, latitude)));
  }

  it('tracks simulated movement, throttles requests and reroutes after sustained deviation', async () => {
    const { result, unmount } = renderHook(() => useNavigation(destination, true));
    move(start[0], start[1]);
    await waitFor(() => expect(result.current.progress?.next).toBe('Rẽ phải vào Phố B'));
    move(105.8405, 21.03);
    expect(result.current.progress?.toNext).toBeCloseTo(52);
    act(() => result.current.refresh());
    expect(requestRoute).toHaveBeenCalledTimes(1);

    move(105.842, 21.031, 13_000);
    move(105.842, 21.031);
    expect(requestRoute).toHaveBeenCalledTimes(1);
    expect(result.current.progress).toBeUndefined();
    move(105.842, 21.031);
    expect(requestRoute).toHaveBeenCalledTimes(2);
    await waitFor(() => expect(result.current.loading).toBe(false));
    move(end[0], end[1]);
    expect(result.current.near).toBe(true);
    unmount();
    expect(clearWatch).toHaveBeenCalledWith(17);
  });

  it('shows the provider route when the starting fix is beside the road', async () => {
    const { result } = renderHook(() => useNavigation(destination, true));
    move(105.84, 21.0305);
    await waitFor(() => expect(result.current.progress?.remaining).toBe(215));
    expect(result.current.status).toMatch(/điểm bắt đầu trên đường/);
    move(105.84, 21.03051, 13_000);
    move(105.84, 21.03049);
    move(105.84, 21.0305);
    expect(requestRoute).toHaveBeenCalledTimes(1);
    move(105.8405, 21.03);
    expect(result.current.status).toBe('');
    expect(result.current.progress?.remaining).toBeCloseTo(163);
  });

  it('explains permission and provider failures, stops in the background and aborts on exit', async () => {
    const { result, unmount } = renderHook(() => useNavigation(destination, true));
    act(() => fail({ code: 1 } as GeolocationPositionError));
    expect(result.current.status).toMatch(/chưa cấp quyền/);
    expect(clearWatch).toHaveBeenCalledWith(17);
    expect(requestRoute).not.toHaveBeenCalled();
    act(() => result.current.refresh());
    vi.mocked(requestRoute).mockRejectedValueOnce(new Error('unavailable'));
    move(start[0], start[1]);
    await waitFor(() => expect(result.current.status).toMatch(/Chưa tìm được lộ trình/));
    move(start[0], start[1]);
    expect(requestRoute).toHaveBeenCalledTimes(1);

    hidden = true;
    const previous = success;
    act(() => document.dispatchEvent(new Event('visibilitychange')));
    act(() => previous(position(start[0], start[1])));
    expect(result.current.fix).toBeUndefined();
    expect(result.current.status).toMatch(/chế độ nền/);
    hidden = false;
    act(() => document.dispatchEvent(new Event('visibilitychange')));
    vi.mocked(requestRoute).mockImplementationOnce(() => new Promise(() => undefined));
    move(start[0], start[1], 31_000);
    const signal = vi.mocked(requestRoute).mock.lastCall?.[2];
    expect(signal?.aborted).toBe(false);
    unmount();
    expect(signal?.aborted).toBe(true);
  });
});

describe('Vietnamese voice guidance', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('speaks once per cue in Vietnamese and cancels on disable', () => {
    const speak = vi.fn();
    const cancel = vi.fn();
    vi.stubGlobal('speechSynthesis', {
      getVoices: () => [{ lang: 'vi-VN', localService: true }],
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      speak,
      cancel,
    });
    vi.stubGlobal(
      'SpeechSynthesisUtterance',
      class {
        constructor(public text: string) {}
      },
    );
    const { result, rerender } = renderHook(
      ({ message }) => useVietnameseVoice(message, 'same-turn'),
      { initialProps: { message: 'Sắp tới, rẽ phải.' } },
    );
    expect(result.current.available).toBe(true);
    expect(speak).not.toHaveBeenCalled();
    act(() => result.current.toggle());
    expect(speak).toHaveBeenCalledWith(
      expect.objectContaining({ text: 'Sắp tới, rẽ phải.', lang: 'vi-VN' }),
    );
    rerender({ message: 'Rẽ phải.' });
    expect(speak).toHaveBeenCalledTimes(1);
    act(() => result.current.toggle());
    expect(cancel).toHaveBeenCalledOnce();
  });

  it('leaves controls unavailable when speech synthesis is missing', () => {
    const { result } = renderHook(() => useVietnameseVoice('Rẽ phải', 'turn'));
    expect(result.current.available).toBe(false);
  });
});
