import { LocateFixed, Search } from 'lucide-react';
import { useEffect, useId, useRef, useState, type MouseEvent } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { MapPanel } from './MapPanel';
import { coordinates, locationError, type Coordinates } from './location';
import { getErrorMessage, getApiError } from '@/features/auth/lib/error-messages';
import {
  geocodingAvailable,
  lookupPlace,
  placeDetails,
  searchPlaces,
  type PlaceSuggestion,
} from './geocoding';

export function AddressPinPicker({
  point,
  addressText,
  onChange,
}: {
  point: Coordinates | null;
  addressText: string;
  onChange: (point: Coordinates | null) => void;
}) {
  const [showMap, setShowMap] = useState(false);
  const [query, setQuery] = useState<string>();
  const [places, setPlaces] = useState<PlaceSuggestion[]>([]);
  const [available, setAvailable] = useState<boolean>();
  const [status, setStatus] = useState('');
  const [busy, setBusy] = useState(false);
  const [follow, setFollow] = useState(true);
  const searchId = useId();
  const request = useRef<AbortController | null>(null);
  const lastRequest = useRef(-Infinity);
  const cache = useRef(new Map<string, { value: unknown; expires: number }>());
  const searchText = query ?? addressText;

  useEffect(
    () => () => {
      request.current?.abort();
    },
    [],
  );

  useEffect(() => {
    if (!showMap || available !== undefined) return;
    const controller = new AbortController();
    geocodingAvailable(controller.signal).then(setAvailable, () => {
      if (!controller.signal.aborted) setAvailable(false);
    });
    return () => controller.abort();
  }, [showMap, available]);

  function select(next: Coordinates | null, pan: boolean) {
    request.current?.abort();
    setBusy(false);
    setPlaces([]);
    setStatus('');
    setFollow(pan);
    onChange(next);
  }

  async function geocode<T>(
    key: string,
    load: (signal: AbortSignal) => Promise<T>,
    show: (value: T) => void,
    throttle: boolean,
  ) {
    if (busy) return;
    const cached = cache.current.get(key);
    if (cached && cached.expires > Date.now()) {
      show(cached.value as T);
      return;
    }
    if (throttle && performance.now() - lastRequest.current < 1_000) {
      setStatus('Vui lòng chờ một chút rồi thử lại.');
      return;
    }
    lastRequest.current = performance.now();
    const controller = new AbortController();
    request.current = controller;
    setStatus('');
    setBusy(true);
    try {
      const value = await load(controller.signal);
      if (controller.signal.aborted) return;
      if (cache.current.size >= 16) cache.current.clear();
      cache.current.set(key, { value, expires: Date.now() + 5 * 60_000 });
      show(value);
    } catch (error) {
      if (!controller.signal.aborted)
        setStatus(
          getApiError(error)
            ? getErrorMessage(error)
            : 'Chưa tra cứu được địa chỉ. Bạn vẫn có thể tự đặt ghim.',
        );
    } finally {
      if (!controller.signal.aborted) setBusy(false);
    }
  }

  function locate() {
    if (!navigator.geolocation || !window.isSecureContext) {
      setStatus(locationError());
      return;
    }
    const controller = new AbortController();
    request.current = controller;
    setBusy(true);
    setStatus('Đang tìm vị trí của bạn…');
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        if (controller.signal.aborted) return;
        const next = coordinates(coords.latitude, coords.longitude);
        if (next) select(next, true);
        else {
          setBusy(false);
        }
        if (!next || !Number.isFinite(coords.accuracy) || coords.accuracy > 50) {
          setStatus('GPS chưa chính xác. Hãy kiểm tra và chỉnh ghim trên bản đồ.');
        }
      },
      (error) => {
        if (controller.signal.aborted) return;
        setBusy(false);
        setStatus(locationError(error.code));
      },
      { enableHighAccuracy: true, timeout: 12_000, maximumAge: 0 },
    );
  }

  function search() {
    const text = searchText.trim();
    if (text.length < 3) return;
    setPlaces([]);
    void geocode(
      `search:${text}`,
      (signal) => searchPlaces(text, point, signal),
      (results) => {
        setPlaces(results);
        setStatus(
          results.length ? '' : 'Chưa tìm thấy địa chỉ. Hãy thử từ khóa khác hoặc tự đặt ghim.',
        );
      },
      true,
    );
  }

  function choose(event: MouseEvent<HTMLButtonElement>) {
    const place = places[Number(event.currentTarget.dataset.index)];
    if (!place) return;
    void geocode(
      `place:${place.id}`,
      (signal) => placeDetails(place.id, signal),
      (result) => {
        select(result.point, true);
        setStatus(result.name || place.description);
      },
      false,
    );
  }

  return (
    <div className="grid gap-3 rounded-xl border p-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-sm font-semibold">
          {point ? 'Đã ghim vị trí dịch vụ' : 'Ghim vị trí trên bản đồ (không bắt buộc)'}
        </p>
        <Button
          type="button"
          variant="outline"
          size="sm"
          aria-expanded={showMap}
          onClick={() => {
            if (showMap) {
              request.current?.abort();
              setBusy(false);
              setStatus('');
              setPlaces([]);
            }
            setShowMap(!showMap);
          }}
        >
          {showMap ? 'Đóng bản đồ' : 'Mở bản đồ'}
        </Button>
      </div>
      {showMap && (
        <>
          <p className="text-xs text-muted-foreground">
            Nhà cung cấp bản đồ nhận vùng đang xem. Thao tác tìm địa chỉ hoặc tra cứu ghim gửi nội
            dung tìm kiếm hoặc tọa độ đến dịch vụ tra cứu. Kiểm tra ghim và các trường địa chỉ trước
            khi lưu.
          </p>
          {available ? (
            <div className="grid gap-2">
              <Label htmlFor={searchId}>Tìm địa chỉ trên bản đồ</Label>
              <div className="flex gap-2">
                <Input
                  id={searchId}
                  value={searchText}
                  maxLength={400}
                  onChange={(event) => {
                    setQuery(event.target.value);
                    setPlaces([]);
                  }}
                  onKeyDown={(event) => {
                    if (event.key === 'Enter') {
                      event.preventDefault();
                      search();
                    }
                  }}
                  disabled={busy}
                />
                <Button
                  type="button"
                  variant="outline"
                  onClick={search}
                  disabled={busy || searchText.trim().length < 3}
                >
                  <Search aria-hidden="true" /> Tìm
                </Button>
              </div>
              {places.length > 0 && (
                <ul className="grid gap-1">
                  {places.map((place, index) => (
                    <li key={place.id}>
                      <Button
                        type="button"
                        variant="outline"
                        aria-label={place.description}
                        disabled={busy}
                        className="h-auto w-full flex-col items-start gap-0.5 py-2 text-left whitespace-normal"
                        data-index={index}
                        onClick={choose}
                      >
                        <span className="font-semibold">{place.title}</span>
                        {place.subtitle && (
                          <span className="text-xs font-normal text-muted-foreground">
                            {place.subtitle}
                          </span>
                        )}
                      </Button>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          ) : (
            available === false && (
              <p className="text-sm text-muted-foreground">
                Chưa có dịch vụ tra cứu địa chỉ trên bản đồ.
              </p>
            )
          )}
          <MapPanel
            destination={point}
            follow={follow}
            onPan={() => setFollow(false)}
            onPick={(next) => select(next, false)}
          />
          <p className="text-xs text-muted-foreground">
            Chạm vào bản đồ hoặc kéo ghim đến đúng điểm hẹn.
          </p>
          <div className="flex flex-wrap gap-2">
            <Button type="button" variant="outline" size="sm" onClick={locate} disabled={busy}>
              <LocateFixed aria-hidden="true" /> Vị trí của tôi
            </Button>
            {point && available && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={busy}
                onClick={() =>
                  void geocode(
                    `reverse:${point.latitude.toFixed(6)},${point.longitude.toFixed(6)}`,
                    (signal) => lookupPlace(point, signal),
                    setStatus,
                    true,
                  )
                }
              >
                Tra địa chỉ của ghim
              </Button>
            )}
            {point && (
              <Button type="button" variant="ghost" size="sm" onClick={() => select(null, false)}>
                Bỏ ghim
              </Button>
            )}
          </div>
          {status && (
            <p role="status" className="text-sm text-muted-foreground">
              {status}
            </p>
          )}
        </>
      )}
    </div>
  );
}
