# Maps and live navigation

## Local setup

1. Start the backend as described in the README. Flyway applies
   `V20261205121000__add_service_location_coordinates.sql`. It adds nullable latitude and longitude
   pairs to `customer_addresses`, `service_requests`, and `bookings`. Each table checks that the
   coordinates are both absent or both present and within geographic bounds. Existing rows
   keep their addresses with an empty pin. The migration does not geocode old addresses.
2. For address search in the pin picker, create a REST API key at
   [Goong](https://account.goong.io) and set `GOONG_API_KEY` in the root `.env` (server-side only,
   never a `VITE_*` variable). Restart the backend. Without a key customers can still place the
   pin by tapping the map or using **Vị trí của tôi**, but the search box is hidden.
3. Copy `frontend/.env.example` to `frontend/.env.local` if needed. Set the router URL to a
   service you control or have permission to use. Restart Vite after changing values. For a
   browser-compatible local setup, serve OSRM on `http://localhost:5000` with CORS enabled for
   `http://localhost:5173` (see below).
4. Use localhost during development or HTTPS on a phone or deployed site. Open a saved address
   or the address step of a service request. Open the map, pick or drag a pin, then save the
   address. As the assigned worker, open a confirmed booking and select **Bắt đầu di chuyển**.
   Select **Bật GPS và dẫn đường** to share a starting position with the routing provider.

### Run OSRM on localhost

With Docker running, save a Vietnam `.osm.pbf` extract as `.local/osrm/vietnam.osm.pbf` in the
repository root. Use a smaller regional extract if your machine has limited memory. See
[Geofabrik's Vietnam downloads](https://download.geofabrik.de/asia/vietnam/index.html).
For example, to build only the Đà Nẵng area, save the full download as `.local/osrm/vietnam-full.osm.pbf`
and run the following with [Osmium](https://osmcode.org/osmium-tool/) installed:

```bash
osmium extract --strategy complete_ways -b 107.45,15.55,108.65,16.5 \
  .local/osrm/vietnam-full.osm.pbf -o .local/osrm/vietnam.osm.pbf
```

From the repository root, build the routing graph once for the chosen extract, then start OSRM:

```bash
image=ghcr.io/project-osrm/osrm-backend:v6.0.0
data="$PWD/.local/osrm:/data"
docker run --rm --user "$(id -u):$(id -g)" -v "$data" "$image" osrm-extract --threads 3 -p /opt/car.lua /data/vietnam.osm.pbf
docker run --rm --user "$(id -u):$(id -g)" -v "$data" "$image" osrm-partition --threads 3 /data/vietnam.osrm
docker run --rm --user "$(id -u):$(id -g)" -v "$data" "$image" osrm-customize --threads 3 /data/vietnam.osrm
docker run -d --name homivo-osrm --log-driver none -p 127.0.0.1:5000:5000 -v "$data:ro" "$image" osrm-routed --algorithm mld /data/vietnam.osrm
```

Set `VITE_ROUTER_URL=http://127.0.0.1:5000` in `frontend/.env.development.local` and restart Vite. This loopback
address works when the browser runs on the same machine as OSRM. Routing coverage depends on the
extract used to build the graph. OSRM looks for a routable road within 200 metres of each endpoint. To bring an existing container
back up, run `docker start homivo-osrm`. For a phone or deployment, use an HTTPS routing endpoint
reachable from that device.

**Mở dẫn đường** displays the map immediately for bookings with a pin. **Bật GPS và dẫn đường**
requests location permission and calculates the route. A booking created before its address had
a pin keeps its original snapshot. Use the address or Google Maps fallback for that booking, or
save the pin before creating a new request when testing navigation.

| Setting | Behavior |
| --- | --- |
| `VITE_GOONG_MAPTILES_KEY` | Goong **Maptiles** key (public; restrict it to your domains in the Goong console). When set, the base map is Goong's vector map rendered by MapLibre inside Leaflet (`GoongBaseLayer`), loaded only when a map opens. Use it in production: Goong is reachable on Vietnamese networks (VNPT DNS blocks `openstreetmap.org`) and depicts Vietnamese sovereignty as required. Empty = raster tiles from `VITE_MAP_TILE_URL`. |
| `VITE_GOONG_STYLE_URL` | Optional Goong style JSON. Default `https://tiles.goong.io/assets/goong_map_web.json`. |
| `VITE_MAP_TILE_URL` | XYZ tile template such as `https://tiles.example.com/{z}/{x}/{y}.png`. The fallback is the OpenStreetMap public tile service for eligible light use. |
| `VITE_MAP_TILE_ATTRIBUTION` | Optional provider credit displayed alongside OpenStreetMap attribution. Use trusted deployment configuration for this value. |
| `GOONG_API_KEY` (backend `.env`) | Goong REST API key for address search and pin lookup. Empty disables search; manual pinning still works. `GOONG_REQUESTS_PER_MINUTE` (default 30) limits lookups per customer. |
| `VITE_ROUTER_URL` | OSRM-compatible base URL for `/route/v1/<profile>/<lon>,<lat>;<lon>,<lat>`. Must return full GeoJSON geometry and steps. Empty disables routing. |
| `VITE_ROUTER_PROFILE` | URL profile identifier configured by the provider. Default `driving`. |
| `VITE_ROUTER_MODE` | Defaults to `car`. Set to `motorcycle` only for a backend actually using a motorcycle routing graph. The URL profile name alone does not select an OSRM graph. |

For development provider setup, see [OSRM backend setup](https://github.com/Project-OSRM/osrm-backend#quick-start). The
[OSRM HTTP API](https://project-osrm.org/docs/v5.24.0/api/) documents the response used by the router adapter.

Keep credentials in a gateway. `VITE_*` settings are public build inputs. Allow HTTPS requests
to the configured hosts in the deployment CSP. Provider requests omit cookies and browser
referrers. Tile requests use standard browser caching and send the referrer required by the
[OpenStreetMap tile usage policy](https://operations.osmfoundation.org/policies/tiles/). Choose a
tile provider with suitable terms and capacity before deploying for regular marketplace traffic.
Address search goes through the backend (`/api/v1/customer/geocoding/**`, customers only), which
calls Goong `Place/AutoComplete`, `Place/Detail` and `Geocode`, so the key never reaches the
browser. Search returns suggestions without coordinates; choosing one fetches its coordinates and
places the pin. Search and reverse lookup require an explicit action with a one-second interval in
the picker. The backend shares a ten-minute cache and limits each customer per minute; set the
overall quota in the Goong console. Queries, coordinates and request URLs (they contain the key)
are never logged.

## Data and navigation lifecycle

- The customer saves an optional coordinate pair through the existing address API. The request
  snapshots it at publication or when selecting a saved address during an edit. Choosing **Giữ
  địa chỉ hiện tại của yêu cầu** preserves the existing snapshot. A booking copies that snapshot
  at quotation acceptance. Later address book edits leave both snapshots intact.
- Marketplace and pre-acceptance quotation views use province and ward. The customer owns their
  address and request views. Existing booking ownership and worker assignment checks protect the
  destination returned by the booking API. Cancellation removes the destination from the worker
  response. Administrative access follows the existing authorization rules.
- `CONFIRMED` can preview the saved pin. GPS starts only in the active `ON_THE_WAY` navigation view
  after the worker opts in. In addition to the realtime change signal and foreground revalidation,
  the booking is refreshed every 15 seconds while navigation is open. On arrival, cancellation,
  authorization loss, or exit, the watch is cleared and pending routing requests are aborted.
  The watch also stops in hidden tabs and starts again on return. A worker can return to details
  and reopen navigation from the current booking.
- React Leaflet renders the provider geometry and markers. Each usable fix is projected onto the
  route near recent progress. Remaining distance and time use OSRM step values, prorated for the
  current step. Vietnamese instructions are derived from provider maneuvers. Three successive
  fixes more than 45 m away (adjusted for GPS accuracy) trigger route recalculation. Routing
  starts at most once every 12 seconds per session, with a 30-second automatic retry interval
  after failures. First acquisition and recomputing may briefly show the map without estimates.
- Fixes older than 15 seconds or less accurate than 50 m are rejected. Device heading requires a
  moving fix with accuracy within 25 m. The nearby message appears when the distance to the pin
  plus reported GPS uncertainty fits inside 80 m. Only the worker's confirmation calls the arrival
  endpoint. Worker GPS fixes never go to the Homivo API, and no GPS history is stored.
- Voice is optional and needs a local Vietnamese voice exposed by the browser. It gives a cue
  within 120 m of the upcoming maneuver and a nearby cue, with deduplication and spacing.
  Visual instructions remain available without a voice.

## Fallbacks and verification

Estimated times use provider speeds and omit live traffic. With an automobile graph the route
may differ from the route a motorcycle can use. Directions can be inaccurate where mapping
coverage is poor, especially at alleys, parallel roads, and multi-level junctions. The address,
arrival notes, call, chat, copy, optional Google Maps, and manual arrival remain available when
in-app routing is unavailable. Opening Google Maps shares the destination with Google.

Automated navigation tests inject browser GPS fixes and OSRM-shaped responses. For a manual
desktop check via Chrome DevTools Sensors, override location and change coordinates along a
configured route, then off-route for three fixes, and close or background navigation to verify
cleanup. A real phone is useful for checking permissions and whether its Vietnamese voice is
available. Homivo ships no simulation controls.
