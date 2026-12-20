package com.kinetic.app.data.local;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads bundled offline JSON catalogs (898 exercises & 50 Egyptian/Arabic foods) from assets.
 */
public final class SeedCatalogLoader {
    private static final Gson GSON = new Gson();
    private static volatile List<ExerciseEntry> cachedExercises;
    private static volatile Map<String, ExerciseEntry> exerciseById;
    private static volatile List<FoodEntry> cachedFoods;

    public static final class ExerciseEntry {
        public String _id;
        public String nameEn;
        public String nameAr;
        public List<String> primaryMuscles;
        public List<String> secondaryMuscles;
        public String equipment;
        public String level;
        public List<String> instructionsAr;
        public List<String> instructionsEn;
        public List<String> imageUrls;
        public String youtubeVideoId;
    }

    public static final class FoodEntry {
        public String _id;
        public String nameEn;
        public String nameAr;
        public double servingSizeG;
        public double caloriesPer100g;
        public double proteinPer100g;
        public double carbsPer100g;
        public double fatPer100g;
    }

    private SeedCatalogLoader() {}

    public static List<ExerciseEntry> loadExercises(Context context) {
        if (cachedExercises != null) return cachedExercises;
        synchronized (SeedCatalogLoader.class) {
            if (cachedExercises != null) return cachedExercises;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(context.getApplicationContext().getAssets().open("exercises_seed.json"), StandardCharsets.UTF_8))) {
                Type listType = new TypeToken<List<ExerciseEntry>>() {}.getType();
                List<ExerciseEntry> items = GSON.fromJson(reader, listType);
                cachedExercises = items != null ? items : Collections.emptyList();
                Map<String, ExerciseEntry> map = new HashMap<>(cachedExercises.size() * 2);
                for (ExerciseEntry e : cachedExercises) {
                    if (e._id != null) map.put(e._id, e);
                }
                exerciseById = map;
                return cachedExercises;
            } catch (Exception e) {
                return Collections.emptyList();
            }
        }
    }

    public static List<FoodEntry> loadArabicFoods(Context context) {
        if (cachedFoods != null) return cachedFoods;
        synchronized (SeedCatalogLoader.class) {
            if (cachedFoods != null) return cachedFoods;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(context.getApplicationContext().getAssets().open("arabic_foods_seed.json"), StandardCharsets.UTF_8))) {
                Type listType = new TypeToken<List<FoodEntry>>() {}.getType();
                List<FoodEntry> items = GSON.fromJson(reader, listType);
                cachedFoods = items != null ? items : Collections.emptyList();
                return cachedFoods;
            } catch (Exception e) {
                return Collections.emptyList();
            }
        }
    }

    public static ExerciseEntry findExerciseById(Context context, String id) {
        if (id == null || id.isEmpty()) return null;
        loadExercises(context);
        return exerciseById != null ? exerciseById.get(id) : null;
    }

    public static String muscleLabelAr(String muscle) {
        if (muscle == null) return "جسم كامل";
        switch (muscle.toLowerCase()) {
            case "chest": return "صدر";
            case "lats":
            case "middle back":
            case "lower back":
            case "back": return "ظهر";
            case "shoulders": return "أكتاف";
            case "quadriceps": return "رجلين";
            case "hamstrings": return "خلفيات";
            case "glutes": return "أرداف";
            case "calves": return "سمانة";
            case "biceps": return "بايسبس";
            case "triceps": return "ترايسبس";
            case "forearms": return "سواعد";
            case "abdominals": return "بطن";
            case "traps": return "ترابيس";
            default: return muscle;
        }
    }

    public static String equipmentLabelAr(String equip) {
        if (equip == null || equip.isEmpty()) return "وزن الجسم";
        switch (equip.toLowerCase()) {
            case "barbell": return "بار";
            case "dumbbell": return "دمبل";
            case "cable": return "كابل";
            case "machine": return "جهاز";
            case "body only": return "وزن الجسم";
            case "kettlebells": return "كيتل بل";
            case "bands": return "أستك مقاومة";
            case "e-z curl bar": return "بار زجزاج";
            default: return equip;
        }
    }
}
