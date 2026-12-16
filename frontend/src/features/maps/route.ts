import { z } from 'zod';
import { latLng, metresBetween, offset, type Coordinates } from './location';

const geometry = z.object({
  type: z.literal('LineString'),
  coordinates: z
    .array(z.tuple([z.number().min(-180).max(180), z.number().min(-90).max(90)]))
    .min(2),
});
const stepSchema = z.object({
  distance: z.number().nonnegative(),
  duration: z.number().nonnegative(),
  name: z.string(),
  geometry,
  maneuver: z.object({
    type: z.string(),
    modifier: z.string().optional(),
    exit: z.number().int().positive().optional(),
  }),
});
type ProviderStep = z.infer<typeof stepSchema>;

const routeSchema = z.object({
  code: z.literal('Ok'),
  routes: z
    .array(
      z.object({
        geometry,
        legs: z.array(z.object({ steps: z.array(stepSchema).min(1) })).min(1),
      }),
    )
    .min(1),
});

const direction: Record<string, string> = {
  left: 'Rẽ trái',
  right: 'Rẽ phải',
  'sharp left': 'Rẽ gấp sang trái',
  'sharp right': 'Rẽ gấp sang phải',
  'slight left': 'Chếch trái',
  'slight right': 'Chếch phải',
  straight: 'Đi thẳng',
  uturn: 'Quay đầu',
};

function instruction({ maneuver: { type, modifier, exit }, name }: ProviderStep) {
  if (type === 'arrive') return 'Đến điểm hẹn';
  const turn = direction[modifier ?? ''];
  let action = 'Đi theo lộ trình';
  switch (type) {
    case 'depart':
      action = 'Bắt đầu đi';
      break;
    case 'continue':
    case 'new name':
      action = turn ?? 'Tiếp tục';
      break;
    case 'turn':
    case 'end of road':
      action = turn ?? action;
      break;
    case 'merge':
      action = 'Nhập làn';
      break;
    case 'fork':
      action = modifier?.includes('left')
        ? 'Giữ bên trái'
        : modifier?.includes('right')
          ? 'Giữ bên phải'
          : action;
      break;
    case 'on ramp':
      action = 'Đi lên đường dẫn';
      break;
    case 'off ramp':
      action = 'Đi theo lối ra';
      break;
    case 'roundabout':
    case 'rotary':
    case 'roundabout turn':
      action = exit ? `Vào vòng xuyến, đi theo lối ra thứ ${exit}` : 'Đi vào vòng xuyến';
      break;
    case 'exit roundabout':
    case 'exit rotary':
      action = 'Ra khỏi vòng xuyến';
      break;
    case 'notification':
      action = 'Tiếp tục theo lộ trình';
      break;
  }
  return name ? `${action} vào ${name}` : action;
}

interface Segment {
  from: Coordinates;
  to: Coordinates;
  start: number;
  end: number;
}

export function parseRoute(payload: unknown) {
  const [route] = routeSchema.parse(payload).routes;
  const segments: Segment[] = [];
  let length = 0;
  const steps = route.legs
    .flatMap((leg) => leg.steps)
    .map((step) => {
      const start = length;
      const points = step.geometry.coordinates.map(([longitude, latitude]) => ({
        latitude,
        longitude,
      }));
      points.slice(1).forEach((to, index) => {
        const from = points[index];
        const end = length + metresBetween(from, to);
        if (end > length) segments.push({ from, to, start: length, end });
        length = end;
      });
      const [turn] = points;
      const cue = `${turn.latitude.toFixed(4)},${turn.longitude.toFixed(4)}:${step.maneuver.type}:${step.maneuver.modifier ?? ''}`;
      return {
        cue,
        start,
        end: length,
        distance: step.distance,
        duration: step.duration,
        instruction: instruction(step),
        type: step.maneuver.type,
        modifier: step.maneuver.modifier,
      };
    });
  if (!segments.length) throw new Error('Empty route');
  return {
    segments,
    steps,
    line: route.geometry.coordinates.map(([longitude, latitude]) =>
      latLng({ latitude, longitude }),
    ),
  };
}

export type Route = ReturnType<typeof parseRoute>;

export function projectOnRoute(route: Route, point: Coordinates, min = 0, max = Infinity) {
  let best: { along: number; crossTrack: number } | null = null;
  for (const segment of route.segments) {
    if (segment.end < min || segment.start > max) continue;
    const end = offset(segment.from, segment.to);
    const target = offset(segment.from, point);
    const span = segment.end - segment.start;
    const fraction = Math.min(
      1,
      (max - segment.start) / span,
      Math.max(
        0,
        (min - segment.start) / span,
        (end.x * target.x + end.y * target.y) / (end.x ** 2 + end.y ** 2),
      ),
    );
    const crossTrack = Math.hypot(target.x - fraction * end.x, target.y - fraction * end.y);
    if (!best || crossTrack < best.crossTrack - 0.5) {
      best = { along: segment.start + span * fraction, crossTrack };
    }
  }
  return best;
}

export function routeProgress(route: Route, along: number) {
  let remaining = 0;
  let seconds = 0;
  let nextIndex = -1;
  let toNext = 0;
  for (const [index, step] of route.steps.entries()) {
    const length = step.end - step.start;
    const fraction =
      length > 0
        ? Math.max(0, Math.min(1, (step.end - along) / length))
        : Number(step.start > along);
    const distance = step.distance * fraction;
    if (nextIndex < 0 && step.type !== 'depart' && step.start >= along - 0.5) nextIndex = index;
    if (nextIndex < 0) toNext += distance;
    remaining += distance;
    seconds += step.duration * fraction;
  }
  const maneuver = route.steps[nextIndex];
  return {
    remaining,
    seconds,
    nextIndex,
    next: maneuver?.instruction ?? null,
    cue: maneuver?.cue ?? null,
    modifier: maneuver?.modifier,
    type: maneuver?.type,
    toNext,
  };
}
