import type { KeyValueStore } from '../../config/store.js';

export interface NormalizedExternalFood {
  id: string;
  barcode: string | null;
  nameEn: string;
  nameAr: string;
  source: 'OFF' | 'USDA';
  servingSizeG: number;
  caloriesPer100g: number;
  proteinPer100g: number;
  carbsPer100g: number;
  fatPer100g: number;
}

const OFF_PRODUCT_BASE = 'https://world.openfoodfacts.org/api/v2/product';
const OFF_SEARCH_URL = 'https://world.openfoodfacts.org/cgi/search.pl';
const USDA_SEARCH_URL = 'https://api.nal.usda.gov/fdc/v1/foods/search';
const FETCH_TIMEOUT_MS = 10_000;

function toNum(v: unknown, fallback = 0): number {
  const n = typeof v === 'number' ? v : Number(v);
  return Number.isFinite(n) && n >= 0 ? Math.round(n * 10) / 10 : fallback;
}

export class FoodExternalService {
  private readonly usdaApiKey: string;
  private readonly store: KeyValueStore;
  private readonly fetchFn: typeof fetch;

  constructor(usdaApiKey: string, store: KeyValueStore, fetchFn: typeof fetch = fetch) {
    this.usdaApiKey = usdaApiKey;
    this.store = store;
    this.fetchFn = fetchFn;
  }

  private async fetchJson<T>(url: string): Promise<T | null> {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), FETCH_TIMEOUT_MS);
    try {
      const res = await this.fetchFn(url, {
        headers: {
          'User-Agent': 'FitTrackAI/1.0 (https://fittrack.local)',
          Accept: 'application/json',
        },
        signal: controller.signal,
      });
      if (!res.ok) return null;
      return (await res.json()) as T;
    } catch {
      return null;
    } finally {
      clearTimeout(timer);
    }
  }

  async lookupBarcode(rawCode: string): Promise<NormalizedExternalFood | null> {
    const barcode = rawCode.replace(/[^0-9]/g, '');
    if (!barcode) return null;

    const cacheKey = `food:barcode:${barcode}`;
    const cached = await this.store.getJson<NormalizedExternalFood>(cacheKey);
    if (cached) return cached;

    const payload = await this.fetchJson<{
      status?: number;
      product?: {
        code?: string;
        product_name?: string;
        product_name_ar?: string;
        serving_quantity?: number | string;
        nutriments?: Record<string, unknown>;
      };
    }>(`${OFF_PRODUCT_BASE}/${encodeURIComponent(barcode)}.json`);

    if (!payload || payload.status !== 1 || !payload.product) {
      return null;
    }

    const p = payload.product;
    const n = p.nutriments ?? {};
    const nameEn = (p.product_name || p.product_name_ar || `Product ${barcode}`).trim();
    const nameAr = (p.product_name_ar || nameEn).trim();

    const normalized: NormalizedExternalFood = {
      id: `off-${barcode}`,
      barcode,
      nameEn,
      nameAr,
      source: 'OFF',
      servingSizeG: toNum(p.serving_quantity, 100) || 100,
      caloriesPer100g: toNum(n['energy-kcal_100g'] ?? n['energy-kcal']),
      proteinPer100g: toNum(n['proteins_100g'] ?? n['proteins']),
      carbsPer100g: toNum(n['carbohydrates_100g'] ?? n['carbohydrates']),
      fatPer100g: toNum(n['fat_100g'] ?? n['fat']),
    };

    await this.store.setJson(cacheKey, normalized, 7 * 86_400);
    return normalized;
  }

  async searchUsda(query: string, limit = 10): Promise<NormalizedExternalFood[]> {
    const q = query.trim();
    if (!q) return [];

    const cacheKey = `food:usda:${q.toLowerCase()}:${limit}`;
    const cached = await this.store.getJson<NormalizedExternalFood[]>(cacheKey);
    if (cached) return cached;

    const url = `${USDA_SEARCH_URL}?query=${encodeURIComponent(q)}&pageSize=${limit}&api_key=${encodeURIComponent(this.usdaApiKey)}`;
    const payload = await this.fetchJson<{
      foods?: Array<{
        fdcId: number;
        description: string;
        foodNutrients?: Array<{ nutrientName?: string; unitName?: string; value?: number }>;
      }>;
    }>(url);

    const results: NormalizedExternalFood[] = (payload?.foods ?? []).map((item) => {
      const nutrients = item.foodNutrients ?? [];
      const findNutrient = (nameFragment: string, unit?: string): number => {
        const hit = nutrients.find(
          (fn) =>
            fn.nutrientName?.toLowerCase().includes(nameFragment.toLowerCase()) &&
            (!unit || fn.unitName?.toUpperCase() === unit),
        );
        return toNum(hit?.value);
      };

      return {
        id: `usda-${item.fdcId}`,
        barcode: null,
        nameEn: item.description,
        nameAr: item.description,
        source: 'USDA',
        servingSizeG: 100,
        caloriesPer100g: findNutrient('Energy', 'KCAL'),
        proteinPer100g: findNutrient('Protein'),
        carbsPer100g: findNutrient('Carbohydrate'),
        fatPer100g: findNutrient('Total lipid'),
      };
    });

    if (results.length > 0) {
      await this.store.setJson(cacheKey, results, 86_400);
    }
    return results;
  }

  async searchOpenFoodFactsText(query: string, limit = 8): Promise<NormalizedExternalFood[]> {
    const q = query.trim();
    if (!q) return [];

    const cacheKey = `food:offsearch:${q.toLowerCase()}:${limit}`;
    const cached = await this.store.getJson<NormalizedExternalFood[]>(cacheKey);
    if (cached) return cached;

    const url = `${OFF_SEARCH_URL}?search_terms=${encodeURIComponent(q)}&search_simple=1&action=process&json=1&page_size=${limit}`;
    const payload = await this.fetchJson<{
      products?: Array<{
        code?: string;
        product_name?: string;
        product_name_ar?: string;
        serving_quantity?: number | string;
        nutriments?: Record<string, unknown>;
      }>;
    }>(url);

    const results: NormalizedExternalFood[] = (payload?.products ?? [])
      .filter((p) => Boolean(p.product_name || p.product_name_ar))
      .map((p, idx) => {
        const n = p.nutriments ?? {};
        const nameEn = (p.product_name || p.product_name_ar || 'Unknown').trim();
        return {
          id: `off-${p.code || idx}`,
          barcode: p.code || null,
          nameEn,
          nameAr: (p.product_name_ar || nameEn).trim(),
          source: 'OFF' as const,
          servingSizeG: toNum(p.serving_quantity, 100) || 100,
          caloriesPer100g: toNum(n['energy-kcal_100g'] ?? n['energy-kcal']),
          proteinPer100g: toNum(n['proteins_100g'] ?? n['proteins']),
          carbsPer100g: toNum(n['carbohydrates_100g'] ?? n['carbohydrates']),
          fatPer100g: toNum(n['fat_100g'] ?? n['fat']),
        };
      });

    if (results.length > 0) {
      await this.store.setJson(cacheKey, results, 86_400);
    }
    return results;
  }
}
