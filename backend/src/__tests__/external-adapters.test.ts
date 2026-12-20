import { describe, it, expect, vi } from 'vitest';
import { MemoryKeyValueStore } from '../config/store.js';
import { FoodExternalService } from '../modules/catalog/food-external.service.js';
import { OverpassService } from '../modules/ai/overpass.service.js';

describe('External Food (OFF/USDA) & Overpass Restaurant Adapters', () => {
  it('fetches barcode from Open Food Facts v2 and caches subsequent lookups', async () => {
    const store = new MemoryKeyValueStore();
    const mockFetch = vi.fn(async () =>
      new Response(
        JSON.stringify({
          status: 1,
          product: {
            code: '6221007001234',
            product_name: 'Greek Yogurt Plain',
            product_name_ar: 'زبادي يوناني سادة',
            serving_quantity: 170,
            nutriments: {
              'energy-kcal_100g': 75,
              proteins_100g: 10.2,
              carbohydrates_100g: 3.8,
              fat_100g: 2.0,
            },
          },
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      ),
    );

    const svc = new FoodExternalService('DEMO_KEY', store, mockFetch as unknown as typeof fetch);
    const first = await svc.lookupBarcode('6221007001234');
    const second = await svc.lookupBarcode('6221007001234');

    expect(first?.nameAr).toBe('زبادي يوناني سادة');
    expect(first?.proteinPer100g).toBe(10.2);
    expect(second).toEqual(first);
    expect(mockFetch).toHaveBeenCalledTimes(1);
  });

  it('searches USDA FoodData Central and normalizes macros', async () => {
    const store = new MemoryKeyValueStore();
    const mockFetch = vi.fn(async () =>
      new Response(
        JSON.stringify({
          foods: [
            {
              fdcId: 171077,
              description: 'Chicken, broilers or fryers, breast, meat only, roasted',
              foodNutrients: [
                { nutrientName: 'Energy', unitName: 'KCAL', value: 165 },
                { nutrientName: 'Protein', unitName: 'G', value: 31 },
                { nutrientName: 'Carbohydrate, by difference', unitName: 'G', value: 0 },
                { nutrientName: 'Total lipid (fat)', unitName: 'G', value: 3.6 },
              ],
            },
          ],
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      ),
    );

    const svc = new FoodExternalService('DEMO_KEY', store, mockFetch as unknown as typeof fetch);
    const results = await svc.searchUsda('chicken breast');
    expect(results).toHaveLength(1);
    expect(results[0]?.caloriesPer100g).toBe(165);
    expect(results[0]?.proteinPer100g).toBe(31);
  });

  it('OverpassService fetches nearby eateries, rounds coordinates for privacy-safe caching, and returns clean cards', async () => {
    const store = new MemoryKeyValueStore();
    const mockFetch = vi.fn(async () =>
      new Response(
        JSON.stringify({
          elements: [
            {
              type: 'node',
              id: 901,
              lat: 29.9602,
              lon: 31.2569,
              tags: {
                name: 'Lychee Healthy Bar',
                amenity: 'cafe',
                cuisine: 'salad;healthy',
                'addr:street': 'Road 9, Maadi',
              },
            },
          ],
        }),
        { status: 200, headers: { 'content-type': 'application/json' } },
      ),
    );

    const overpass = new OverpassService(store, mockFetch as unknown as typeof fetch);
    const spots1 = await overpass.findNearbyRestaurants(29.9602123, 31.2569888, 4000);
    const spots2 = await overpass.findNearbyRestaurants(29.9604, 31.2568, 4000);

    expect(spots1).toHaveLength(1);
    expect(spots1[0]?.name).toBe('Lychee Healthy Bar');
    expect(spots1[0]?.mapsUrl).toContain('29.9602,31.2569');
    expect(spots2).toEqual(spots1);
    expect(mockFetch).toHaveBeenCalledTimes(1);
  });
});
