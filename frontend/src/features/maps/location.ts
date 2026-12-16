export interface Coordinates {
  latitude: number;
  longitude: number;
}

export function coordinates(
  latitude?: number | null,
  longitude?: number | null,
): Coordinates | null {
  if (
    latitude == null ||
    longitude == null ||
    !(Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180)
  ) {
    return null;
  }
  return { latitude, longitude };
}

export function latLng(point: Coordinates): [number, number] {
  return [point.latitude, point.longitude];
}

const radians = Math.PI / 180;
const earthRadius = 6_371_000;

export function metresBetween(a: Coordinates, b: Coordinates) {
  const halfLat = ((b.latitude - a.latitude) * radians) / 2;
  const halfLng = ((b.longitude - a.longitude) * radians) / 2;
  const h =
    Math.sin(halfLat) ** 2 +
    Math.cos(a.latitude * radians) * Math.cos(b.latitude * radians) * Math.sin(halfLng) ** 2;
  return 2 * earthRadius * Math.asin(Math.min(1, Math.sqrt(h)));
}

/** Local east/north distances for projecting onto one road segment. */
export function offset(origin: Coordinates, point: Coordinates) {
  const longitudeDelta = ((point.longitude - origin.longitude + 540) % 360) - 180;
  return {
    x: longitudeDelta * radians * Math.cos(origin.latitude * radians) * earthRadius,
    y: (point.latitude - origin.latitude) * radians * earthRadius,
  };
}

export function locationError(code?: number) {
  switch (code) {
    case 1:
      return 'Bạn chưa cấp quyền vị trí. Hãy bật quyền trong cài đặt trình duyệt rồi thử lại.';
    case 2:
      return 'Chưa nhận được vị trí. Hãy bật dịch vụ định vị và thử lại ngoài trời.';
    case 3:
      return 'GPS phản hồi chậm. Hãy kiểm tra tín hiệu rồi thử lại.';
    default:
      return 'Thiết bị cần hỗ trợ định vị và kết nối HTTPS.';
  }
}
