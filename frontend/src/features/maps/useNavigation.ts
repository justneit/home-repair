import { useEffect, useRef, useState } from 'react';
import { coordinates, locationError, metresBetween, type Coordinates } from './location';
import { requestRoute } from './providers';
import { parseRoute, projectOnRoute, routeProgress, type Route } from './route';

const MAX_AGE = 15_000;
const MAX_ACCURACY = 50;
const REROUTE_INTERVAL = 12_000;
const RETRY_INTERVAL = 30_000;

export interface Fix {
  point: Coordinates;
  accuracy: number;
  time: number;
  heading: number | null;
  speed: number | null;
}

export function toFix(position: GeolocationPosition, now: number): Fix | null {
  const { latitude, longitude, accuracy, speed, heading } = position.coords;
  const point = coordinates(latitude, longitude);
  if (
    !point ||
    !Number.isFinite(position.timestamp) ||
    now - position.timestamp > MAX_AGE ||
    position.timestamp > now + 2_000 ||
    !Number.isFinite(accuracy) ||
    accuracy < 0 ||
    accuracy > MAX_ACCURACY
  ) {
    return null;
  }
  return {
    point,
    accuracy,
    time: position.timestamp,
    speed: speed != null && Number.isFinite(speed) && speed >= 0 ? speed : null,
    heading:
      heading != null &&
      Number.isFinite(heading) &&
      heading >= 0 &&
      heading < 360 &&
      speed != null &&
      Number.isFinite(speed) &&
      speed >= 2 &&
      accuracy <= 25
        ? heading
        : null,
  };
}

interface NavigationState {
  status: string;
  fix?: Fix;
  route?: Route;
  progress?: ReturnType<typeof routeProgress>;
  near: boolean;
  loading: boolean;
}

const initial: NavigationState = { status: 'Đang tìm tín hiệu GPS…', near: false, loading: false };

export function useNavigation(destination: Coordinates | null, enabled: boolean) {
  const [state, setState] = useState<NavigationState>(initial);
  const [attempt, setAttempt] = useState(0);
  const refreshRef = useRef<() => void>(() => undefined);
  const { latitude, longitude } = destination ?? {};

  useEffect(() => {
    if (!enabled || latitude == null || longitude == null) return;
    const gps = navigator.geolocation;
    if (!gps || !window.isSecureContext) {
      const timer = window.setTimeout(() => setState({ ...initial, status: locationError() }), 0);
      return () => window.clearTimeout(timer);
    }
    const target = { latitude, longitude };
    let watch: number | undefined;
    let active = true;
    let generation = 0;
    let request: AbortController | undefined;
    let fix: Fix | undefined;
    let lastTimestamp = -Infinity;
    let route: Route | undefined;
    let routeOrigin: Coordinates | undefined;
    let along = 0;
    let lastMatchedTime = 0;
    let deviation = 0;
    let lastRequest = -Infinity;
    let failed = false;

    function publish(status: string, showProgress = false) {
      setState({
        status,
        fix,
        route,
        progress: showProgress && route && fix ? routeProgress(route, along) : undefined,
        near: Boolean(fix && metresBetween(fix.point, target) + fix.accuracy <= 80),
        loading: Boolean(request),
      });
    }

    function expireFix(status: string) {
      fix = undefined;
      request?.abort();
      request = undefined;
      publish(status);
    }

    async function loadRoute() {
      if (
        !fix ||
        Date.now() - fix.time > MAX_AGE ||
        request ||
        document.hidden ||
        performance.now() - lastRequest < REROUTE_INTERVAL
      )
        return;
      lastRequest = performance.now();
      const origin = fix.point;
      const controller = new AbortController();
      request = controller;
      publish(route ? 'Đang cập nhật lộ trình…' : 'Đang tìm lộ trình…');
      try {
        const result = parseRoute(await requestRoute(origin, target, controller.signal));
        if (!active || controller.signal.aborted || !fix) return;
        request = undefined;
        route = result;
        routeOrigin = origin;
        along = 0;
        lastMatchedTime = 0;
        deviation = 0;
        failed = false;
        match(fix);
      } catch {
        if (!active || controller.signal.aborted) return;
        request = undefined;
        failed = true;
        publish(
          'Chưa tìm được lộ trình. Hãy kiểm tra điểm hẹn, tín hiệu GPS hoặc vùng hỗ trợ rồi thử lại.',
        );
      }
    }

    function match(current: Fix) {
      if (!route) {
        publish(
          failed ? 'Chưa tìm được lộ trình. Hãy thử tải lại tuyến đường.' : 'Đang tìm lộ trình…',
        );
        if (!failed || performance.now() - lastRequest >= RETRY_INTERVAL) void loadRoute();
        return;
      }
      const elapsed = lastMatchedTime ? Math.max(0, (current.time - lastMatchedTime) / 1000) : 0;
      const advance = Math.max(160, Math.min(1_500, elapsed * Math.max(35, current.speed ?? 0)));
      const projection = projectOnRoute(
        route,
        current.point,
        Math.max(0, along - 45),
        along + advance,
      );
      if (!projection || projection.crossTrack > Math.max(45, current.accuracy * 1.5)) {
        // The provider may start the route on a nearby road when GPS starts off the road.
        if (
          !request &&
          !failed &&
          lastMatchedTime === 0 &&
          routeOrigin &&
          metresBetween(current.point, routeOrigin) <= Math.max(20, current.accuracy)
        ) {
          deviation = 0;
          publish('Quãng đường và thời gian tính từ điểm bắt đầu trên đường gần bạn.', true);
          return;
        }
        deviation += 1;
        publish(failed ? 'Chưa cập nhật được lộ trình.' : 'GPS ở ngoài lộ trình. Đang kiểm tra…');
        if (deviation >= 3 && (!failed || performance.now() - lastRequest >= RETRY_INTERVAL))
          void loadRoute();
        return;
      }
      deviation = 0;
      failed = false;
      along = Math.max(along, projection.along);
      lastMatchedTime = current.time;
      publish(request ? 'Đang cập nhật lộ trình…' : '', !request);
    }

    function stopWatch() {
      generation += 1;
      if (watch !== undefined) gps.clearWatch(watch);
      watch = undefined;
    }

    function startWatch() {
      const token = ++generation;
      watch = gps.watchPosition(
        (position) => {
          if (
            !active ||
            token !== generation ||
            document.hidden ||
            position.timestamp <= lastTimestamp
          )
            return;
          const current = toFix(position, Date.now());
          if (!current) {
            expireFix('Tín hiệu GPS yếu hoặc đã cũ. Hãy di chuyển đến nơi thoáng.');
            return;
          }
          lastTimestamp = current.time;
          fix = current;
          match(current);
        },
        (error) => {
          if (!active || token !== generation || document.hidden) return;
          if (error.code === 1) stopWatch();
          expireFix(locationError(error.code));
        },
        { enableHighAccuracy: true, timeout: 15_000, maximumAge: 0 },
      );
    }

    function visibility() {
      if (document.hidden) {
        stopWatch();
        route = undefined;
        expireFix('Đã tạm dừng định vị khi Homivo ở chế độ nền.');
      } else {
        publish('Đang lấy lại tín hiệu GPS…');
        startWatch();
      }
    }

    refreshRef.current = () => {
      if (!fix) {
        setState(initial);
        setAttempt((value) => value + 1);
      } else if (!request && performance.now() - lastRequest < REROUTE_INTERVAL) {
        publish('Vui lòng chờ vài giây rồi tải lại tuyến đường.', deviation === 0);
      } else {
        void loadRoute();
      }
    };
    const tick = window.setInterval(() => {
      if (fix && Date.now() - fix.time > MAX_AGE) {
        expireFix('Vị trí đã cũ. Đang chờ tín hiệu GPS mới…');
      }
    }, 1_000);
    document.addEventListener('visibilitychange', visibility);
    if (!document.hidden) startWatch();
    return () => {
      active = false;
      stopWatch();
      request?.abort();
      document.removeEventListener('visibilitychange', visibility);
      window.clearInterval(tick);
      refreshRef.current = () => undefined;
    };
  }, [attempt, enabled, latitude, longitude]);

  return { ...(enabled ? state : initial), refresh: () => refreshRef.current() };
}
