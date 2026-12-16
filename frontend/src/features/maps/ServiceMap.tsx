import { divIcon, type LatLng } from 'leaflet';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { MapContainer, Marker, Polyline, TileLayer, useMap, useMapEvents } from 'react-leaflet';
import { Button } from '@/components/ui/button';
import { latLng, type Coordinates } from './location';
import { GoongBaseLayer } from './GoongBaseLayer';
import { goongMaptilesKey, tileAttribution, tileUrl } from './providers';
import 'leaflet/dist/leaflet.css';

const pin = divIcon({
  className: '',
  html: '<span class="block size-6 -rotate-45 rounded-full rounded-bl-none border-[3px] border-card bg-primary ring-2 ring-primary"></span>',
  iconSize: [24, 24],
  iconAnchor: [12, 27],
});

const vietnam: Coordinates = { latitude: 16.07, longitude: 108.22 };
const toPoint = ({ lat, lng }: LatLng) => ({ latitude: lat, longitude: ((lng + 540) % 360) - 180 });

function MapControls({
  center,
  follow,
  recenter,
  onPan,
  onPick,
}: {
  center: Coordinates;
  follow: boolean;
  recenter: number;
  onPan?: () => void;
  onPick?: (point: Coordinates) => void;
}) {
  const map = useMap();
  const { latitude, longitude } = center;
  useMapEvents({
    click: (event) => onPick?.(toPoint(event.latlng)),
    dragstart: () => onPan?.(),
  });
  useEffect(() => {
    if (follow) map.setView([latitude, longitude], Math.max(16, map.getZoom()), { animate: false });
  }, [map, latitude, longitude, follow, recenter]);
  return (
    onPick && (
      <Button
        type="button"
        size="sm"
        variant="outline"
        className="absolute right-2 bottom-7 z-[500]"
        onClick={() => onPick(toPoint(map.getCenter()))}
      >
        Đặt ghim ở tâm
      </Button>
    )
  );
}

export function ServiceMap({
  destination,
  worker,
  heading,
  line,
  onPick,
  onPan,
  recenter = 0,
  follow = false,
  className = 'h-64',
}: {
  destination?: Coordinates | null;
  worker?: Coordinates | null;
  heading?: number | null;
  line?: [number, number][];
  onPick?: (point: Coordinates) => void;
  onPan?: () => void;
  recenter?: number;
  follow?: boolean;
  className?: string;
}) {
  const [tilesFailed, setTilesFailed] = useState(false);
  const [tileRetry, setTileRetry] = useState(0);
  const failTiles = useCallback(() => setTilesFailed(true), []);
  const workerIcon = useMemo(
    () =>
      divIcon({
        className: '',
        html:
          heading != null && Number.isFinite(heading)
            ? `<span class="grid size-8 place-items-center rounded-full border-2 border-card bg-primary text-lg text-primary-foreground" style="transform:rotate(${heading}deg)">▲</span>`
            : '<span class="block size-6 rounded-full border-[5px] border-primary bg-card ring-2 ring-card"></span>',
        iconSize: heading == null ? [24, 24] : [32, 32],
        iconAnchor: heading == null ? [12, 12] : [16, 16],
      }),
    [heading],
  );
  const center = worker ?? destination ?? vietnam;

  return (
    <div className={`relative isolate overflow-hidden rounded-xl border bg-muted ${className}`}>
      <MapContainer
        className="h-full w-full !bg-muted"
        center={latLng(center)}
        zoom={destination || worker ? 16 : 5}
        maxBounds={[
          [-85, -180],
          [85, 180],
        ]}
        scrollWheelZoom={false}
      >
        {goongMaptilesKey ? (
          <GoongBaseLayer key={tileRetry} onError={failTiles} />
        ) : (
          <TileLayer
            key={tileRetry}
            url={tileUrl}
            attribution={tileAttribution}
            maxZoom={19}
            noWrap
            eventHandlers={{ tileerror: failTiles }}
          />
        )}
        <MapControls
          center={center}
          follow={follow && Boolean(worker || destination)}
          recenter={recenter}
          onPan={onPan}
          onPick={onPick}
        />
        {line && (
          <Polyline
            positions={line}
            pathOptions={{ color: 'var(--primary)', weight: 6, opacity: 0.9 }}
          />
        )}
        {destination && (
          <Marker
            position={latLng(destination)}
            icon={pin}
            alt="Điểm hẹn"
            title="Điểm hẹn"
            draggable={Boolean(onPick)}
            eventHandlers={{ dragend: (event) => onPick?.(toPoint(event.target.getLatLng())) }}
          />
        )}
        {worker && (
          <Marker
            position={latLng(worker)}
            icon={workerIcon}
            alt="Vị trí của bạn"
            title="Vị trí của bạn"
          />
        )}
      </MapContainer>
      {tilesFailed && (
        <div
          className="absolute top-2 right-2 left-14 z-[500] flex flex-wrap items-center justify-between gap-1 rounded-lg border bg-card p-2 text-xs text-card-foreground"
          role="status"
        >
          Chưa tải được bản đồ nền.
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => {
              setTilesFailed(false);
              setTileRetry((value) => value + 1);
            }}
          >
            Tải lại
          </Button>
        </div>
      )}
    </div>
  );
}
