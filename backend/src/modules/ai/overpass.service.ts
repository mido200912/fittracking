import type { KeyValueStore } from '../../config/store.js';

export interface OverpassRestaurantSpot {
  osmId: string;
  name: string;
  area: string;
  cuisine: string;
  lat: number;
  lon: number;
  mapsUrl: string;
}

const OVERPASS_ENDPOINT = 'https://overpass-api.de/api/interpreter';
const OVERPASS_TIMEOUT_MS = 10_000;

export class OverpassService {
  private readonly store: KeyValueStore;
  private readonly fetchFn: typeof fetch;

  constructor(store: KeyValueStore, fetchFn: typeof fetch = fetch) {
    this.store = store;
    this.fetchFn = fetchFn;
  }

  /**
   * Rounds GPS coordinates to ~1.1km grid (2 decimal places) so exact user locations
   * are never persisted or exposed as high-precision cache keys.
   */
  private coarseGridKey(lat: number, lon: number, radiusMeters: number): string {
    const rLat = Math.round(lat * 100) / 100;
    const rLon = Math.round(lon * 100) / 100;
    return `osm:restaurants:${rLat}:${rLon}:${Math.round(radiusMeters / 500) * 500}`;
  }

  async findNearbyRestaurants(
    lat: number,
    lon: number,
    radiusMeters = 5000,
  ): Promise<OverpassRestaurantSpot[]> {
    const clampedRadius = Math.min(Math.max(radiusMeters, 500), 10_000);
    const cacheKey = this.coarseGridKey(lat, lon, clampedRadius);
    const cached = await this.store.getJson<OverpassRestaurantSpot[]>(cacheKey);
    if (cached) return cached;

    const query = `[out:json][timeout:8];
(
  node["amenity"~"restaurant|cafe|fast_food"]["name"](around:${clampedRadius},${lat},${lon});
);
out body 25;`;

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), OVERPASS_TIMEOUT_MS);

    try {
      const res = await this.fetchFn(OVERPASS_ENDPOINT, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          'User-Agent': 'FitTrackAI/1.0',
        },
        body: `data=${encodeURIComponent(query)}`,
        signal: controller.signal,
      });

      if (!res.ok) return [];

      const payload = (await res.json()) as {
        elements?: Array<{
          id: number;
          lat?: number;
          lon?: number;
          tags?: Record<string, string>;
        }>;
      };

      const spots: OverpassRestaurantSpot[] = (payload.elements ?? [])
        .filter((el) => typeof el.lat === 'number' && typeof el.lon === 'number' && Boolean(el.tags?.name))
        .slice(0, 15)
        .map((el) => {
          const tags = el.tags ?? {};
          const elLat = el.lat as number;
          const elLon = el.lon as number;
          const area =
            [tags['addr:street'], tags['addr:suburb'], tags['addr:city']]
              .filter(Boolean)
              .join(', ') || 'Nearby';
          return {
            osmId: String(el.id),
            name: tags.name ?? 'Restaurant',
            area,
            cuisine: tags.cuisine || tags.amenity || 'restaurant',
            lat: elLat,
            lon: elLon,
            mapsUrl: `https://www.google.com/maps/search/?api=1&query=${elLat},${elLon}`,
          };
        });

      await this.store.setJson(cacheKey, spots, 86_400);
      return spots;
    } catch {
      return [];
    } finally {
      clearTimeout(timer);
    }
  }
}
