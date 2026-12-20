package com.kinetic.app.ui.coach;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.chip.ChipGroup;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.KineticDao;
import com.kinetic.app.data.local.SeedCatalogLoader;
import com.kinetic.app.data.local.entity.FoodLogEntity;
import com.kinetic.app.data.local.entity.PlaylistEntity;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.data.remote.ApiClient;
import com.kinetic.app.ui.playlists.PlaylistDetailActivity;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;
import com.kinetic.app.widget.WidgetRefresher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CoachFragment extends Fragment {
    private TextView tvOutput;
    private ProgressBar pbLoading;
    private LinearLayout resultsContainer;
    private TextView tabWorkout, tabMeals, tabSearch, tabAsk;
    private View panelWorkout, panelMeals, panelSearch, panelAsk;

    private int selectedDays = 4;
    private String selectedEquipMode = "GYM";
    private String selectedDiet = "HIGH_PROTEIN";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_coach, container, false);

        tvOutput = root.findViewById(R.id.tv_coach_output);
        pbLoading = root.findViewById(R.id.pb_coach_loading);
        resultsContainer = root.findViewById(R.id.coach_results_container);

        tabWorkout = root.findViewById(R.id.tab_coach_workout);
        tabMeals = root.findViewById(R.id.tab_coach_meals);
        tabSearch = root.findViewById(R.id.tab_coach_search);
        tabAsk = root.findViewById(R.id.tab_coach_ask);

        panelWorkout = root.findViewById(R.id.panel_coach_workout);
        panelMeals = root.findViewById(R.id.panel_coach_meals);
        panelSearch = root.findViewById(R.id.panel_coach_search);
        panelAsk = root.findViewById(R.id.panel_coach_ask);

        EditText etMealQuery = root.findViewById(R.id.et_meal_search_query);
        EditText etQuestion = root.findViewById(R.id.et_coach_question);
        ChipGroup cgDays = root.findViewById(R.id.chip_group_days);
        ChipGroup cgEquip = root.findViewById(R.id.chip_group_equip);
        ChipGroup cgDiet = root.findViewById(R.id.chip_group_diet);

        View btnWorkout = root.findViewById(R.id.btn_build_workout);
        View btnMeals = root.findViewById(R.id.btn_build_meals);
        View btnSearchMeals = root.findViewById(R.id.btn_search_meals);
        View btnAsk = root.findViewById(R.id.btn_ask_coach);
        View btnWeekly = root.findViewById(R.id.btn_weekly_checkin);

        for (View v : new View[]{btnWorkout, btnMeals, btnSearchMeals, btnAsk, btnWeekly}) {
            TactileTouchListener.attach(v);
        }

        tabWorkout.setOnClickListener(v -> selectTab(0));
        tabMeals.setOnClickListener(v -> selectTab(1));
        tabSearch.setOnClickListener(v -> selectTab(2));
        tabAsk.setOnClickListener(v -> selectTab(3));

        // Quick question suggestion chips
        View.OnClickListener quickQ = v -> {
            if (v instanceof TextView) {
                String q = ((TextView) v).getText().toString();
                etQuestion.setText(q);
                askCoachQuestion(q);
            }
        };
        root.findViewById(R.id.chip_q1).setOnClickListener(quickQ);
        root.findViewById(R.id.chip_q2).setOnClickListener(quickQ);
        root.findViewById(R.id.chip_q3).setOnClickListener(quickQ);

        cgDays.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_days_3) selectedDays = 3;
            else if (id == R.id.chip_days_5) selectedDays = 5;
            else if (id == R.id.chip_days_6) selectedDays = 6;
            else selectedDays = 4;
        });

        cgEquip.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_eq_home) selectedEquipMode = "HOME";
            else if (id == R.id.chip_eq_body) selectedEquipMode = "BODY";
            else selectedEquipMode = "GYM";
        });

        cgDiet.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_diet_egypt) selectedDiet = "BUDGET_EGYPT";
            else if (id == R.id.chip_diet_balanced) selectedDiet = "BALANCED";
            else if (id == R.id.chip_diet_lowcarb) selectedDiet = "LOW_CARB";
            else selectedDiet = "HIGH_PROTEIN";
        });

        btnWorkout.setOnClickListener(v -> { KineticMotion.hapticTick(v); generateWorkoutPlan(); });
        btnMeals.setOnClickListener(v -> { KineticMotion.hapticTick(v); generateMealPlan(); });
        btnSearchMeals.setOnClickListener(v -> {
            KineticMotion.hapticTick(v);
            searchHealthyMeals(etMealQuery.getText().toString().trim());
        });
        btnAsk.setOnClickListener(v -> {
            String q = etQuestion.getText().toString().trim();
            if (q.isEmpty()) {
                Toast.makeText(getContext(), "اكتب سؤالك أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            KineticMotion.hapticTick(v);
            askCoachQuestion(q);
        });
        btnWeekly.setOnClickListener(v -> { KineticMotion.hapticTick(v); runWeeklyCheckin(); });

        selectTab(0);
        return root;
    }

    private void selectTab(int index) {
        TextView[] tabs = {tabWorkout, tabMeals, tabSearch, tabAsk};
        View[] panels = {panelWorkout, panelMeals, panelSearch, panelAsk};
        for (int i = 0; i < tabs.length; i++) {
            boolean active = (i == index);
            tabs[i].setBackgroundResource(active ? R.drawable.bg_pill_signal : 0);
            tabs[i].setTextColor(requireContext().getColor(active ? R.color.kinetic_signal : R.color.kinetic_muted));
            panels[i].setVisibility(active ? View.VISIBLE : View.GONE);
        }
    }

    private void setLoading(boolean loading) {
        if (pbLoading != null) pbLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    private void generateWorkoutPlan() {
        setLoading(true);
        tvOutput.setText("جاري تصميم جدول تمارينك المخصص حسب بياناتك وإصاباتك...");
        resultsContainer.removeAllViews();

        AppDatabase.IO.execute(() -> {
            UserProfileEntity profile = AppDatabase.getInstance(requireContext()).kineticDao().getProfile();
            JsonObject body = new JsonObject();
            body.addProperty("daysPerWeek", selectedDays);
            body.addProperty("goal", profile != null && profile.goal != null ? profile.goal : "MAINTAIN");
            body.addProperty("lang", "ar");

            JsonArray equip = new JsonArray();
            if ("BODY".equals(selectedEquipMode)) {
                equip.add("body only");
            } else if ("HOME".equals(selectedEquipMode)) {
                equip.add("dumbbell");
                equip.add("body only");
            } else {
                equip.add("barbell");
                equip.add("dumbbell");
                equip.add("cable");
                equip.add("machine");
                equip.add("body only");
            }
            body.add("equipment", equip);

            JsonArray injuries = new JsonArray();
            if (profile != null && profile.injuriesCsv != null && !profile.injuriesCsv.trim().isEmpty()) {
                for (String s : profile.injuriesCsv.split(",")) {
                    String t = s.trim().toUpperCase(Locale.US);
                    if (!t.isEmpty()) injuries.add(t);
                }
            }
            body.add("injuries", injuries);

            ApiClient.getService(requireContext()).buildWorkoutPlan(body).enqueue(new Callback<JsonObject>() {
                @Override
                public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                    if (!isAdded()) return;
                    setLoading(false);
                    if (res.isSuccessful() && res.body() != null && res.body().has("playlists")) {
                        JsonArray pls = res.body().getAsJsonArray("playlists");
                        String programTitle = res.body().has("programTitle")
                                ? res.body().get("programTitle").getAsString()
                                : "برنامجك التدريبي";
                        String summary = res.body().has("summary") ? res.body().get("summary").getAsString() : "";
                        saveAndRenderGeneratedPlaylists(pls, programTitle, summary);
                    } else {
                        tvOutput.setText("تعذر إنشاء الجدول الآن (HTTP " + res.code() + ") — حاول مرة أخرى.");
                    }
                }

                @Override
                public void onFailure(Call<JsonObject> call, Throwable t) {
                    if (!isAdded()) return;
                    setLoading(false);
                    tvOutput.setText("تحقق من الاتصال بالإنترنت وحاول مرة أخرى.");
                }
            });
        });
    }

    private void generateMealPlan() {
        setLoading(true);
        tvOutput.setText("جاري تجهيز خطة الوجبات اليومية حسب سعراتك وبروتينك...");
        resultsContainer.removeAllViews();

        AppDatabase.IO.execute(() -> {
            UserProfileEntity profile = AppDatabase.getInstance(requireContext()).kineticDao().getProfile();
            JsonObject body = new JsonObject();
            if (profile != null) {
                body.addProperty("dailyCalories", Math.max(1200, profile.dailyCalories));
                body.addProperty("dailyProteinG", Math.max(60, profile.dailyProteinG));
                JsonArray allergies = new JsonArray();
                if (profile.allergiesCsv != null && !profile.allergiesCsv.trim().isEmpty()) {
                    for (String s : profile.allergiesCsv.split(",")) {
                        String t = s.trim().toUpperCase(Locale.US);
                        if (!t.isEmpty()) allergies.add(t);
                    }
                }
                body.add("allergies", allergies);
            }
            body.addProperty("mealsCount", 4);
            body.addProperty("dietType", selectedDiet);
            body.addProperty("lang", "ar");

            ApiClient.getService(requireContext()).buildMealPlan(body).enqueue(new Callback<JsonObject>() {
                @Override
                public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                    if (!isAdded()) return;
                    setLoading(false);
                    if (res.isSuccessful() && res.body() != null && res.body().has("playlist")) {
                        JsonArray wrap = new JsonArray();
                        wrap.add(res.body().getAsJsonObject("playlist"));
                        saveAndRenderGeneratedPlaylists(wrap, "خطة وجباتك اليومية", "تم الحفظ في قوائم التشغيل — اضغط لفتح الخطة وتسجيل أي وجبة.");
                    } else {
                        tvOutput.setText("تعذر تجهيز خطة الوجبات (HTTP " + res.code() + ") — حاول مرة أخرى.");
                    }
                }

                @Override
                public void onFailure(Call<JsonObject> call, Throwable t) {
                    if (!isAdded()) return;
                    setLoading(false);
                    tvOutput.setText("تحقق من الاتصال بالإنترنت وحاول مرة أخرى.");
                }
            });
        });
    }

    private void searchHealthyMeals(String query) {
        setLoading(true);
        tvOutput.setText("جاري اقتراح أفضل الوجبات الصحية...");
        resultsContainer.removeAllViews();

        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(requireContext()).kineticDao();
            UserProfileEntity profile = dao.getProfile();
            int eaten = dao.getTotalCaloriesForDate(DateUtils.today());
            int remaining = profile != null ? Math.max(350, profile.dailyCalories - eaten) : 650;

            JsonObject body = new JsonObject();
            body.addProperty("query", query.isEmpty() ? "وجبات صحية مصرية عالية البروتين وسريعة" : query);
            body.addProperty("maxCalories", Math.min(1200, remaining));
            body.addProperty("minProteinG", 25);
            body.addProperty("dietType", selectedDiet);
            body.addProperty("lang", "ar");

            ApiClient.getService(requireContext()).suggestMeals(body).enqueue(new Callback<JsonObject>() {
                @Override
                public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                    if (!isAdded()) return;
                    setLoading(false);
                    if (res.isSuccessful() && res.body() != null && res.body().has("meals")) {
                        JsonArray meals = res.body().getAsJsonArray("meals");
                        tvOutput.setText("✓ وجدنا لك " + meals.size() + " وجبات صحية — اضغط على أي وجبة لتسجيلها مباشرة في يومك:");
                        renderSuggestedMeals(meals);
                    } else {
                        tvOutput.setText("تعذر اقتراح الوجبات حالياً (HTTP " + res.code() + ").");
                    }
                }

                @Override
                public void onFailure(Call<JsonObject> call, Throwable t) {
                    if (!isAdded()) return;
                    setLoading(false);
                    tvOutput.setText("تحقق من الاتصال بالإنترنت.");
                }
            });
        });
    }

    private void askCoachQuestion(String q) {
        setLoading(true);
        tvOutput.setText("الكابتن يجهّز لك الإجابة...");
        resultsContainer.removeAllViews();
        JsonObject body = new JsonObject();
        body.addProperty("question", q);
        body.addProperty("lang", "ar");
        ApiClient.getService(requireContext()).askCoach(body).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                if (!isAdded()) return;
                setLoading(false);
                if (res.isSuccessful() && res.body() != null && res.body().has("summary")) {
                    tvOutput.setText(res.body().get("summary").getAsString());
                    if (res.body().has("cards")) {
                        JsonArray cards = res.body().getAsJsonArray("cards");
                        LayoutInflater inf = LayoutInflater.from(requireContext());
                        for (JsonElement el : cards) {
                            JsonObject c = el.getAsJsonObject();
                            View row = inf.inflate(R.layout.item_exercise_row, resultsContainer, false);
                            ((TextView) row.findViewById(R.id.tv_item_title)).setText(c.get("title").getAsString());
                            ((TextView) row.findViewById(R.id.tv_item_subtitle)).setText(
                                    c.has("subtitle") ? c.get("subtitle").getAsString() : "");
                            ((TextView) row.findViewById(R.id.tv_item_tag)).setText("نصيحة");
                            resultsContainer.addView(row);
                        }
                    }
                } else {
                    tvOutput.setText("تعذر الرد الآن (HTTP " + res.code() + ") — حاول مرة أخرى.");
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                if (!isAdded()) return;
                setLoading(false);
                tvOutput.setText("تحقق من الاتصال بالإنترنت.");
            }
        });
    }

    private void runWeeklyCheckin() {
        setLoading(true);
        tvOutput.setText("جاري مراجعة تقدّمك الأسبوعي...");
        resultsContainer.removeAllViews();
        JsonObject body = new JsonObject();
        body.addProperty("lang", "ar");
        ApiClient.getService(requireContext()).weeklyCheckin(body).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                if (!isAdded()) return;
                setLoading(false);
                if (res.isSuccessful() && res.body() != null && res.body().has("coachingSummary")) {
                    tvOutput.setText(res.body().get("coachingSummary").getAsString());
                } else {
                    tvOutput.setText("تحتاج على الأقل 3 قراءات وزن و4 أيام تسجيل أكل لإجراء المراجعة الأسبوعية وضبط سعراتك.");
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                if (!isAdded()) return;
                setLoading(false);
                tvOutput.setText("تحقق من الاتصال بالإنترنت.");
            }
        });
    }

    private void saveAndRenderGeneratedPlaylists(JsonArray array, String headline, String summary) {
        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(requireContext()).kineticDao();
            long now = System.currentTimeMillis();
            List<PlaylistEntity> saved = new ArrayList<>();

            for (JsonElement el : array) {
                JsonObject wrapper = el.getAsJsonObject();
                JsonObject pl = wrapper.getAsJsonObject("playlist");
                JsonArray itemsArr = wrapper.getAsJsonArray("items");

                PlaylistEntity pe = new PlaylistEntity();
                pe.id = pl.get("_id").getAsString();
                pe.type = pl.get("type").getAsString();
                pe.title = pl.get("title").getAsString();
                pe.description = pl.has("description") && !pl.get("description").isJsonNull()
                        ? pl.get("description").getAsString() : "";
                pe.source = "COACH";
                pe.updatedAt = now;
                dao.upsertPlaylist(pe);
                saved.add(pe);

                List<PlaylistItemEntity> items = new ArrayList<>();
                for (int i = 0; i < itemsArr.size(); i++) {
                    JsonObject it = itemsArr.get(i).getAsJsonObject();
                    PlaylistItemEntity entity = new PlaylistItemEntity();
                    entity.id = it.has("_id") ? it.get("_id").getAsString() : UUID.randomUUID().toString();
                    entity.playlistId = pe.id;
                    entity.position = i;
                    entity.itemType = it.has("itemType") ? it.get("itemType").getAsString() : "EXERCISE";
                    entity.exerciseId = it.has("exerciseId") && !it.get("exerciseId").isJsonNull()
                            ? it.get("exerciseId").getAsString() : "";
                    entity.title = it.get("title").getAsString();
                    if (it.has("payload") && it.get("payload").isJsonObject()) {
                        JsonObject pay = it.getAsJsonObject("payload");
                        if (pay.has("sets")) entity.sets = pay.get("sets").getAsInt();
                        if (pay.has("repsRange")) entity.repsRange = pay.get("repsRange").getAsString();
                        if (pay.has("restSeconds")) entity.restSeconds = pay.get("restSeconds").getAsInt();
                        if (pay.has("calories")) entity.estimatedCalories = pay.get("calories").getAsInt();
                        if (pay.has("proteinG")) entity.estimatedProteinG = pay.get("proteinG").getAsDouble();
                        if (pay.has("imageUrls") && pay.get("imageUrls").isJsonArray() && pay.getAsJsonArray("imageUrls").size() > 0) {
                            entity.imageUrl = pay.getAsJsonArray("imageUrls").get(0).getAsString();
                        }
                        if (pay.has("ingredients") && pay.get("ingredients").isJsonArray()) {
                            List<String> ing = new ArrayList<>();
                            for (JsonElement ie : pay.getAsJsonArray("ingredients")) ing.add(ie.getAsString());
                            entity.subtitle = String.join(" · ", ing);
                        }
                    }
                    if ((entity.imageUrl == null || entity.imageUrl.isEmpty()) && !entity.exerciseId.isEmpty()) {
                        SeedCatalogLoader.ExerciseEntry ex = SeedCatalogLoader.findExerciseById(requireContext(), entity.exerciseId);
                        if (ex != null && ex.imageUrls != null && !ex.imageUrls.isEmpty()) {
                            entity.imageUrl = ex.imageUrls.get(0);
                        }
                    }
                    entity.updatedAt = now;
                    items.add(entity);
                }
                dao.upsertPlaylistItems(items);
            }

            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                tvOutput.setText("✓ " + headline + (summary != null && !summary.isEmpty() ? "\n" + summary : ""));
                resultsContainer.removeAllViews();
                LayoutInflater inf = LayoutInflater.from(requireContext());
                for (PlaylistEntity pe : saved) {
                    View row = inf.inflate(R.layout.item_exercise_row, resultsContainer, false);
                    ((TextView) row.findViewById(R.id.tv_item_title)).setText(pe.title);
                    ((TextView) row.findViewById(R.id.tv_item_subtitle)).setText("محفوظة في قوائم التشغيل — اضغط للتشغيل الآن");
                    ((TextView) row.findViewById(R.id.tv_item_tag)).setText("فتح ▶");
                    TactileTouchListener.attach(row);
                    row.setOnClickListener(v -> {
                        Intent i = new Intent(requireContext(), PlaylistDetailActivity.class);
                        i.putExtra(PlaylistDetailActivity.EXTRA_PLAYLIST_ID, pe.id);
                        i.putExtra(PlaylistDetailActivity.EXTRA_TITLE, pe.title);
                        startActivity(i);
                    });
                    resultsContainer.addView(row);
                }
                Toast.makeText(getContext(), "تم حفظ الخطط بنجاح ✓", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void renderSuggestedMeals(JsonArray meals) {
        resultsContainer.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(requireContext());
        for (JsonElement el : meals) {
            JsonObject m = el.getAsJsonObject();
            String title = m.has("title") ? m.get("title").getAsString() : "وجبة صحية";
            int cals = m.has("calories") ? m.get("calories").getAsInt() : 400;
            double prot = m.has("proteinG") ? m.get("proteinG").getAsDouble() : 30;
            double carbs = m.has("carbsG") ? m.get("carbsG").getAsDouble() : 40;
            double fat = m.has("fatG") ? m.get("fatG").getAsDouble() : 10;
            String slot = m.has("mealSlot") ? m.get("mealSlot").getAsString() : "LUNCH";

            View row = inf.inflate(R.layout.item_exercise_row, resultsContainer, false);
            ((TextView) row.findViewById(R.id.tv_item_title)).setText(title);
            ((TextView) row.findViewById(R.id.tv_item_subtitle)).setText(
                    String.format(Locale.US, "%d سعرة · بروتين %.0f جم · كارب %.0f جم · دهون %.0f جم", cals, prot, carbs, fat));
            ((TextView) row.findViewById(R.id.tv_item_tag)).setText("+ سجّل");
            TactileTouchListener.attach(row);
            row.setOnClickListener(v -> {
                KineticMotion.hapticTick(v);
                FoodLogEntity log = new FoodLogEntity();
                log.id = UUID.randomUUID().toString();
                log.logDate = DateUtils.today();
                log.mealSlot = slot;
                log.foodName = title;
                log.calories = cals;
                log.proteinG = prot;
                log.carbsG = carbs;
                log.fatG = fat;
                log.updatedAt = System.currentTimeMillis();
                AppDatabase.IO.execute(() -> {
                    AppDatabase.getInstance(requireContext()).kineticDao().upsertFoodLog(log);
                    WidgetRefresher.refreshAll(requireContext());
                    if (isAdded()) {
                        requireActivity().runOnUiThread(() ->
                                Toast.makeText(getContext(), "تم تسجيل \"" + title + "\" في يومك ✓", Toast.LENGTH_SHORT).show());
                    }
                });
            });
            resultsContainer.addView(row);
        }
    }
}
