package com.kinetic.app.ui.nutrition;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.SeedCatalogLoader;
import com.kinetic.app.data.local.entity.FoodLogEntity;
import com.kinetic.app.data.remote.ApiClient;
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

public class QuickLogActivity extends AppCompatActivity {
    public static final String EXTRA_MEAL_SLOT = "meal_slot";

    private int baseCalories = 0;
    private double baseProtein = 0, baseCarbs = 0, baseFat = 0;
    private double multiplier = 1.0;
    private String pendingName = "";
    private boolean pendingQuickEstimate = false;
    private String selectedSlot = "LUNCH";

    private TextView tvResult, tabEgypt, tabText, tabBarcode;
    private View panelEgypt, panelText, panelBarcode, portionControls;
    private TextView btnHalf, btnOne, btnOneHalf, btnTwo;

    private List<SeedCatalogLoader.FoodEntry> allFoods = new ArrayList<>();
    private final List<SeedCatalogLoader.FoodEntry> filteredFoods = new ArrayList<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quick_log);

        tabEgypt = findViewById(R.id.tab_ql_egypt);
        tabText = findViewById(R.id.tab_ql_text);
        tabBarcode = findViewById(R.id.tab_ql_barcode);
        panelEgypt = findViewById(R.id.panel_ql_egypt);
        panelText = findViewById(R.id.panel_ql_text);
        panelBarcode = findViewById(R.id.panel_ql_barcode);

        EditText etFoodSearch = findViewById(R.id.et_food_search);
        EditText etMeal = findViewById(R.id.et_meal_text);
        EditText etBarcode = findViewById(R.id.et_barcode);
        EditText etManName = findViewById(R.id.et_man_name);
        EditText etManCal = findViewById(R.id.et_man_cal);
        EditText etManProt = findViewById(R.id.et_man_prot);
        EditText etManCarb = findViewById(R.id.et_man_carb);
        EditText etManFat = findViewById(R.id.et_man_fat);

        tvResult = findViewById(R.id.tv_log_result);
        portionControls = findViewById(R.id.portion_controls);
        btnHalf = findViewById(R.id.btn_mult_half);
        btnOne = findViewById(R.id.btn_mult_one);
        btnOneHalf = findViewById(R.id.btn_mult_one_half);
        btnTwo = findViewById(R.id.btn_mult_two);

        View btnBack = findViewById(R.id.btn_back_quicklog);
        View btnEstimate = findViewById(R.id.btn_estimate_meal);
        View btnBarcode = findViewById(R.id.btn_lookup_barcode);
        View btnApplyManual = findViewById(R.id.btn_apply_manual);
        View btnSave = findViewById(R.id.btn_save_food_log);
        ChipGroup slotGroup = findViewById(R.id.chip_group_meal_slot);
        RecyclerView rvFoods = findViewById(R.id.rv_local_foods);

        for (View v : new View[]{btnBack, btnEstimate, btnBarcode, btnApplyManual, btnSave}) {
            TactileTouchListener.attach(v);
        }

        btnBack.setOnClickListener(v -> finish());
        tabEgypt.setOnClickListener(v -> selectTab(0));
        tabText.setOnClickListener(v -> selectTab(1));
        tabBarcode.setOnClickListener(v -> selectTab(2));

        // Pre-select meal slot if launched from a Today meal card
        String incomingSlot = getIntent().getStringExtra(EXTRA_MEAL_SLOT);
        if ("BREAKFAST".equals(incomingSlot)) {
            selectedSlot = "BREAKFAST";
            slotGroup.check(R.id.chip_slot_breakfast);
        } else if ("DINNER".equals(incomingSlot)) {
            selectedSlot = "DINNER";
            slotGroup.check(R.id.chip_slot_dinner);
        } else if ("SNACK".equals(incomingSlot)) {
            selectedSlot = "SNACK";
            slotGroup.check(R.id.chip_slot_snack);
        } else {
            selectedSlot = "LUNCH";
            slotGroup.check(R.id.chip_slot_lunch);
        }

        slotGroup.setOnCheckedStateChangeListener((group, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_slot_breakfast) selectedSlot = "BREAKFAST";
            else if (id == R.id.chip_slot_dinner) selectedSlot = "DINNER";
            else if (id == R.id.chip_slot_snack) selectedSlot = "SNACK";
            else selectedSlot = "LUNCH";
        });

        btnHalf.setOnClickListener(v -> setMultiplier(0.5));
        btnOne.setOnClickListener(v -> setMultiplier(1.0));
        btnOneHalf.setOnClickListener(v -> setMultiplier(1.5));
        btnTwo.setOnClickListener(v -> setMultiplier(2.0));

        allFoods = SeedCatalogLoader.loadArabicFoods(this);
        filteredFoods.addAll(allFoods);

        rvFoods.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_exercise_row, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                SeedCatalogLoader.FoodEntry f = filteredFoods.get(position);
                double ratio = (f.servingSizeG > 0 ? f.servingSizeG : 100.0) / 100.0;
                int cals = (int) Math.round(f.caloriesPer100g * ratio);
                double prot = f.proteinPer100g * ratio;
                double carb = f.carbsPer100g * ratio;
                double fat = f.fatPer100g * ratio;

                ((TextView) holder.itemView.findViewById(R.id.tv_item_title)).setText(f.nameAr);
                ((TextView) holder.itemView.findViewById(R.id.tv_item_subtitle)).setText(
                        String.format(Locale.US, "حصة %.0f جم · %d سعرة · بروتين %.0f جم", f.servingSizeG, cals, prot));
                ((TextView) holder.itemView.findViewById(R.id.tv_item_tag)).setText("اختيار");
                TactileTouchListener.attach(holder.itemView);
                holder.itemView.setOnClickListener(v -> {
                    KineticMotion.hapticTick(v);
                    setPendingMeal(f.nameAr, cals, prot, carb, fat, false);
                });
            }

            @Override
            public int getItemCount() {
                return filteredFoods.size();
            }
        };
        rvFoods.setAdapter(adapter);

        etFoodSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String q = s.toString().trim().toLowerCase(Locale.ROOT);
                filteredFoods.clear();
                for (SeedCatalogLoader.FoodEntry f : allFoods) {
                    if (q.isEmpty() ||
                            (f.nameAr != null && f.nameAr.toLowerCase(Locale.ROOT).contains(q)) ||
                            (f.nameEn != null && f.nameEn.toLowerCase(Locale.ROOT).contains(q))) {
                        filteredFoods.add(f);
                    }
                }
                adapter.notifyDataSetChanged();
            }
        });

        btnEstimate.setOnClickListener(v -> {
            String text = etMeal.getText().toString().trim();
            if (text.isEmpty()) {
                Toast.makeText(this, "اكتب وصف وجبتك الأول", Toast.LENGTH_SHORT).show();
                return;
            }
            tvResult.setText("جاري حساب السعرات والبروتين...");
            JsonObject body = new JsonObject();
            body.addProperty("description", text);
            body.addProperty("lang", "ar");

            ApiClient.getService(this).estimateMeal(body).enqueue(new Callback<JsonObject>() {
                @Override
                public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                    if (res.isSuccessful() && res.body() != null && res.body().has("items")) {
                        JsonArray items = res.body().getAsJsonArray("items");
                        int cals = 0;
                        double p = 0, c = 0, f = 0;
                        for (int i = 0; i < items.size(); i++) {
                            JsonObject it = items.get(i).getAsJsonObject();
                            cals += it.get("calories").getAsInt();
                            p += it.get("proteinG").getAsDouble();
                            c += it.get("carbsG").getAsDouble();
                            f += it.get("fatG").getAsDouble();
                        }
                        setPendingMeal(text, cals, p, c, f, true);
                    } else {
                        tvResult.setText("تعذر الحساب الآن (HTTP " + res.code() + ") — جرب الأكل المصري أو الإدخال اليدوي.");
                    }
                }

                @Override
                public void onFailure(Call<JsonObject> call, Throwable t) {
                    tvResult.setText("تعذر الاتصال بالسيرفر — اختار من الأكل المصري الأوفلاين.");
                }
            });
        });

        btnBarcode.setOnClickListener(v -> {
            String code = etBarcode.getText().toString().trim();
            if (code.isEmpty()) {
                Toast.makeText(this, "اكتب رقم الباركود أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            tvResult.setText("جاري البحث عن المنتج بالباركود...");
            ApiClient.getService(this).lookupBarcode(code).enqueue(new Callback<JsonObject>() {
                @Override
                public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                    if (res.isSuccessful() && res.body() != null) {
                        JsonObject b = res.body();
                        String name = b.has("nameAr") ? b.get("nameAr").getAsString() : code;
                        int cals = (int) Math.round(b.get("caloriesPer100g").getAsDouble());
                        double p = b.get("proteinPer100g").getAsDouble();
                        double c = b.get("carbsPer100g").getAsDouble();
                        double f = b.get("fatPer100g").getAsDouble();
                        setPendingMeal(name + " (100 جم)", cals, p, c, f, false);
                    } else {
                        tvResult.setText("المنتج غير موجود في قاعدة الباركود — تقدر تسجّله يدوياً بالأسفل.");
                    }
                }

                @Override
                public void onFailure(Call<JsonObject> call, Throwable t) {
                    tvResult.setText("تحقق من الاتصال بالإنترنت.");
                }
            });
        });

        btnApplyManual.setOnClickListener(v -> {
            String n = etManName.getText().toString().trim();
            if (n.isEmpty()) {
                Toast.makeText(this, "اكتب اسم الوجبة", Toast.LENGTH_SHORT).show();
                return;
            }
            KineticMotion.hapticTick(v);
            setPendingMeal(
                    n,
                    parseInt(etManCal.getText().toString(), 300),
                    parseDouble(etManProt.getText().toString(), 20),
                    parseDouble(etManCarb.getText().toString(), 30),
                    parseDouble(etManFat.getText().toString(), 10),
                    false
            );
        });

        btnSave.setOnClickListener(v -> {
            if (pendingName.isEmpty()) {
                Toast.makeText(this, "اختار وجبة أو احسبها أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            KineticMotion.hapticTick(v);
            FoodLogEntity log = new FoodLogEntity();
            log.id = UUID.randomUUID().toString();
            log.logDate = DateUtils.today();
            log.mealSlot = selectedSlot;
            log.foodName = multiplier != 1.0 ? pendingName + " (" + multiplier + "×)" : pendingName;
            log.calories = (int) Math.round(baseCalories * multiplier);
            log.proteinG = baseProtein * multiplier;
            log.carbsG = baseCarbs * multiplier;
            log.fatG = baseFat * multiplier;
            log.isQuickEstimate = pendingQuickEstimate;
            log.updatedAt = System.currentTimeMillis();

            AppDatabase.IO.execute(() -> {
                AppDatabase.getInstance(this).kineticDao().upsertFoodLog(log);
                runOnUiThread(() -> {
                    WidgetRefresher.refreshAll(this);
                    Toast.makeText(this, "تم حفظ " + log.foodName + " ✓", Toast.LENGTH_SHORT).show();
                    finish();
                });
            });
        });

        selectTab(0);
    }

    private void selectTab(int index) {
        TextView[] tabs = {tabEgypt, tabText, tabBarcode};
        View[] panels = {panelEgypt, panelText, panelBarcode};
        for (int i = 0; i < tabs.length; i++) {
            boolean active = (i == index);
            tabs[i].setBackgroundResource(active ? R.drawable.bg_pill_signal : 0);
            tabs[i].setTextColor(getColor(active ? R.color.kinetic_signal : R.color.kinetic_muted));
            panels[i].setVisibility(active ? View.VISIBLE : View.GONE);
        }
    }

    private void setPendingMeal(String name, int cals, double p, double c, double f, boolean quickEst) {
        this.pendingName = name;
        this.baseCalories = cals;
        this.baseProtein = p;
        this.baseCarbs = c;
        this.baseFat = f;
        this.pendingQuickEstimate = quickEst;
        this.multiplier = 1.0;
        portionControls.setVisibility(View.VISIBLE);
        setMultiplier(1.0);
    }

    private void setMultiplier(double m) {
        this.multiplier = m;
        styleMultBtn(btnHalf, m == 0.5);
        styleMultBtn(btnOne, m == 1.0);
        styleMultBtn(btnOneHalf, m == 1.5);
        styleMultBtn(btnTwo, m == 2.0);
        int cals = (int) Math.round(baseCalories * m);
        tvResult.setText(String.format(Locale.US,
                "✓ %s\n%d سعرة · بروتين %.1f جم · كارب %.1f جم · دهون %.1f جم",
                pendingName, cals, baseProtein * m, baseCarbs * m, baseFat * m));
    }

    private void styleMultBtn(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_pill_signal : R.drawable.bg_input_field);
        tv.setTextColor(getColor(active ? R.color.kinetic_signal : R.color.kinetic_ink));
    }

    private int parseInt(String s, int fb) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fb; }
    }

    private double parseDouble(String s, double fb) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return fb; }
    }
}
