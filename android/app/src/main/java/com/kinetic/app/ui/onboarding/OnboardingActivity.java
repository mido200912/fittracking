package com.kinetic.app.ui.onboarding;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.data.remote.ApiClient;
import com.kinetic.app.domain.MacroCalculator;
import com.kinetic.app.ui.auth.AuthActivity;
import com.kinetic.app.ui.main.MainActivity;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;
import com.kinetic.app.widget.WidgetRefresher;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class OnboardingActivity extends AppCompatActivity {
    private static final String[][] INJURIES = {
            {"KNEE", "الركبة"},
            {"SHOULDER", "الكتف"},
            {"LOWER_BACK", "أسفل الظهر"},
            {"WRIST", "المعصم"},
            {"NECK", "الرقبة"},
    };
    private static final String[][] ALLERGIES = {
            {"DAIRY", "الألبان"},
            {"GLUTEN", "الجلوتين"},
            {"NUTS", "المكسرات"},
            {"PEANUTS", "الفول السوداني"},
            {"EGGS", "البيض"},
            {"FISH", "السمك"},
    };

    private EditText etName, etAge, etWeight, etHeight;
    private SeekBar sbWeight, sbHeight, sbAge;
    private TextView tvStepLabel, tvLiveCals, tvLiveTdee, tvLiveProt, tvLiveCarbs, tvLiveFatWater, tvBmiHint;
    private TextView cardMale, cardFemale;
    private View cardCut, cardMaintain, cardBulk;
    private View step1, step2, step3;
    private View bar1, bar2, bar3;
    private ChipGroup cgActivity, cgInjuries, cgAllergies;
    private MaterialButton btnNext;

    private int currentStep = 1;
    private MacroCalculator.Gender selectedGender = MacroCalculator.Gender.MALE;
    private MacroCalculator.Goal selectedGoal = MacroCalculator.Goal.CUT;
    private MacroCalculator.ActivityLevel selectedActivity = MacroCalculator.ActivityLevel.MODERATE;
    private final Set<String> selectedInjuries = new HashSet<>();
    private final Set<String> selectedAllergies = new HashSet<>();
    private boolean updatingFromSlider = false;
    private boolean updatingFromText = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        etName = findViewById(R.id.et_name);
        etAge = findViewById(R.id.et_age);
        etWeight = findViewById(R.id.et_weight);
        etHeight = findViewById(R.id.et_height);
        sbWeight = findViewById(R.id.sb_weight);
        sbHeight = findViewById(R.id.sb_height);
        sbAge = findViewById(R.id.sb_age);

        tvStepLabel = findViewById(R.id.tv_onb_step_label);
        tvLiveCals = findViewById(R.id.tv_live_calories_big);
        tvLiveTdee = findViewById(R.id.tv_live_tdee_pill);
        tvLiveProt = findViewById(R.id.tv_live_protein);
        tvLiveCarbs = findViewById(R.id.tv_live_carbs);
        tvLiveFatWater = findViewById(R.id.tv_live_fat_water);
        tvBmiHint = findViewById(R.id.tv_bmi_hint);

        cardMale = findViewById(R.id.card_gender_male);
        cardFemale = findViewById(R.id.card_gender_female);
        cardCut = findViewById(R.id.card_goal_cut);
        cardMaintain = findViewById(R.id.card_goal_maintain);
        cardBulk = findViewById(R.id.card_goal_bulk);

        step1 = findViewById(R.id.step_container_1);
        step2 = findViewById(R.id.step_container_2);
        step3 = findViewById(R.id.step_container_3);
        bar1 = findViewById(R.id.step_bar_1);
        bar2 = findViewById(R.id.step_bar_2);
        bar3 = findViewById(R.id.step_bar_3);

        cgActivity = findViewById(R.id.chip_group_activity);
        cgInjuries = findViewById(R.id.chip_group_injuries);
        cgAllergies = findViewById(R.id.chip_group_allergies);
        btnNext = findViewById(R.id.btn_onb_next);
        View btnBack = findViewById(R.id.btn_onb_back);
        View btnAuth = findViewById(R.id.btn_go_auth);

        for (View v : new View[]{cardMale, cardFemale, cardCut, cardMaintain, cardBulk, btnNext, btnBack, btnAuth}) {
            TactileTouchListener.attach(v);
        }

        buildSafetyChips(cgInjuries, INJURIES, selectedInjuries);
        buildSafetyChips(cgAllergies, ALLERGIES, selectedAllergies);

        // Gender handlers
        cardMale.setOnClickListener(v -> {
            KineticMotion.hapticTick(v);
            selectedGender = MacroCalculator.Gender.MALE;
            refreshGenderUi();
            updateLivePreview();
        });
        cardFemale.setOnClickListener(v -> {
            KineticMotion.hapticTick(v);
            selectedGender = MacroCalculator.Gender.FEMALE;
            refreshGenderUi();
            updateLivePreview();
        });

        // Goal handlers
        cardCut.setOnClickListener(v -> selectGoal(MacroCalculator.Goal.CUT, v));
        cardMaintain.setOnClickListener(v -> selectGoal(MacroCalculator.Goal.MAINTAIN, v));
        cardBulk.setOnClickListener(v -> selectGoal(MacroCalculator.Goal.BULK, v));

        // Activity handler
        cgActivity.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_act_sedentary) selectedActivity = MacroCalculator.ActivityLevel.SEDENTARY;
            else if (id == R.id.chip_act_light) selectedActivity = MacroCalculator.ActivityLevel.LIGHT;
            else if (id == R.id.chip_act_active) selectedActivity = MacroCalculator.ActivityLevel.ACTIVE;
            else if (id == R.id.chip_act_athlete) selectedActivity = MacroCalculator.ActivityLevel.ATHLETE;
            else selectedActivity = MacroCalculator.ActivityLevel.MODERATE;
            updateLivePreview();
        });

        // Sliders <-> EditText bi-directional live binding (recalculates on EVERY change!)
        sbWeight.setOnSeekBarChangeListener(new SimpleSeekListener(progress -> {
            if (updatingFromText) return;
            updatingFromSlider = true;
            etWeight.setText(String.valueOf(40 + progress));
            updatingFromSlider = false;
            updateLivePreview();
        }));
        sbHeight.setOnSeekBarChangeListener(new SimpleSeekListener(progress -> {
            if (updatingFromText) return;
            updatingFromSlider = true;
            etHeight.setText(String.valueOf(130 + progress));
            updatingFromSlider = false;
            updateLivePreview();
        }));
        sbAge.setOnSeekBarChangeListener(new SimpleSeekListener(progress -> {
            if (updatingFromText) return;
            updatingFromSlider = true;
            etAge.setText(String.valueOf(14 + progress));
            updatingFromSlider = false;
            updateLivePreview();
        }));

        TextWatcher liveWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (updatingFromSlider) return;
                updatingFromText = true;
                int w = (int) Math.round(parseDouble(etWeight.getText().toString(), 80));
                int h = (int) Math.round(parseDouble(etHeight.getText().toString(), 178));
                int a = parseInt(etAge.getText().toString(), 25);
                sbWeight.setProgress(Math.max(0, Math.min(160, w - 40)));
                sbHeight.setProgress(Math.max(0, Math.min(100, h - 130)));
                sbAge.setProgress(Math.max(0, Math.min(66, a - 14)));
                updatingFromText = false;
                updateLivePreview();
            }
        };
        etWeight.addTextChangedListener(liveWatcher);
        etHeight.addTextChangedListener(liveWatcher);
        etAge.addTextChangedListener(liveWatcher);

        btnBack.setOnClickListener(v -> {
            if (currentStep > 1) {
                setStep(currentStep - 1);
            } else {
                finish();
            }
        });

        btnNext.setOnClickListener(v -> {
            KineticMotion.hapticTick(v);
            if (currentStep < 3) {
                setStep(currentStep + 1);
            } else {
                saveProfileAndFinish();
            }
        });

        btnAuth.setOnClickListener(v -> startActivity(new Intent(this, AuthActivity.class)));

        // Load existing profile if user is editing
        AppDatabase.IO.execute(() -> {
            UserProfileEntity existing = AppDatabase.getInstance(this).kineticDao().getProfile();
            runOnUiThread(() -> {
                if (existing != null) {
                    int currentYear = Calendar.getInstance().get(Calendar.YEAR);
                    int age = Math.max(14, Math.min(80, currentYear - existing.birthYear));
                    if (existing.name != null && !existing.name.isEmpty()) etName.setText(existing.name);
                    selectedGender = "FEMALE".equalsIgnoreCase(existing.gender)
                            ? MacroCalculator.Gender.FEMALE : MacroCalculator.Gender.MALE;
                    if ("MAINTAIN".equalsIgnoreCase(existing.goal)) selectedGoal = MacroCalculator.Goal.MAINTAIN;
                    else if ("BULK".equalsIgnoreCase(existing.goal)) selectedGoal = MacroCalculator.Goal.BULK;
                    else selectedGoal = MacroCalculator.Goal.CUT;

                    if ("SEDENTARY".equalsIgnoreCase(existing.activityLevel)) {
                        selectedActivity = MacroCalculator.ActivityLevel.SEDENTARY;
                        cgActivity.check(R.id.chip_act_sedentary);
                    } else if ("LIGHT".equalsIgnoreCase(existing.activityLevel)) {
                        selectedActivity = MacroCalculator.ActivityLevel.LIGHT;
                        cgActivity.check(R.id.chip_act_light);
                    } else if ("ACTIVE".equalsIgnoreCase(existing.activityLevel)) {
                        selectedActivity = MacroCalculator.ActivityLevel.ACTIVE;
                        cgActivity.check(R.id.chip_act_active);
                    } else if ("ATHLETE".equalsIgnoreCase(existing.activityLevel)) {
                        selectedActivity = MacroCalculator.ActivityLevel.ATHLETE;
                        cgActivity.check(R.id.chip_act_athlete);
                    } else {
                        selectedActivity = MacroCalculator.ActivityLevel.MODERATE;
                        cgActivity.check(R.id.chip_act_moderate);
                    }

                    etAge.setText(String.valueOf(age));
                    etWeight.setText(String.format(Locale.US, "%.0f", existing.weightKg));
                    etHeight.setText(String.format(Locale.US, "%.0f", existing.heightCm));

                    restoreChips(cgInjuries, existing.injuriesCsv, selectedInjuries);
                    restoreChips(cgAllergies, existing.allergiesCsv, selectedAllergies);
                }
                refreshGenderUi();
                refreshGoalUi();
                setStep(1);
                updateLivePreview();
            });
        });
    }

    private void buildSafetyChips(ChipGroup group, String[][] items, Set<String> targetSet) {
        for (String[] pair : items) {
            final String code = pair[0];
            Chip chip = new Chip(this);
            chip.setText(pair[1]);
            chip.setTag(code);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(true);
            chip.setChipBackgroundColorResource(R.color.chip_bg_selector);
            chip.setTextColor(getResources().getColorStateList(R.color.chip_text_selector, null));
            chip.setChipStrokeWidth(1f);
            chip.setChipStrokeColorResource(R.color.kinetic_hairline);
            chip.setOnCheckedChangeListener((btn, checked) -> {
                if (checked) targetSet.add(code);
                else targetSet.remove(code);
            });
            group.addView(chip);
        }
    }

    private void restoreChips(ChipGroup group, String csv, Set<String> targetSet) {
        if (csv == null || csv.trim().isEmpty()) return;
        Set<String> saved = new HashSet<>();
        for (String s : csv.split(",")) {
            String t = s.trim().toUpperCase(Locale.US);
            if (!t.isEmpty()) saved.add(t);
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof Chip) {
                String tag = String.valueOf(child.getTag());
                if (saved.contains(tag)) {
                    ((Chip) child).setChecked(true);
                    targetSet.add(tag);
                }
            }
        }
    }

    private void selectGoal(MacroCalculator.Goal goal, View anchor) {
        KineticMotion.hapticTick(anchor);
        selectedGoal = goal;
        refreshGoalUi();
        updateLivePreview();
    }

    private void refreshGenderUi() {
        boolean male = selectedGender == MacroCalculator.Gender.MALE;
        cardMale.setBackgroundResource(male ? R.drawable.bg_pill_signal : R.drawable.bg_plate_card);
        cardMale.setTextColor(getColor(male ? R.color.kinetic_signal : R.color.kinetic_ink_secondary));
        cardFemale.setBackgroundResource(!male ? R.drawable.bg_pill_signal : R.drawable.bg_plate_card);
        cardFemale.setTextColor(getColor(!male ? R.color.kinetic_signal : R.color.kinetic_ink_secondary));
    }

    private void refreshGoalUi() {
        cardCut.setBackgroundResource(selectedGoal == MacroCalculator.Goal.CUT ? R.drawable.bg_pill_signal : R.drawable.bg_plate_card);
        cardMaintain.setBackgroundResource(selectedGoal == MacroCalculator.Goal.MAINTAIN ? R.drawable.bg_pill_signal : R.drawable.bg_plate_card);
        cardBulk.setBackgroundResource(selectedGoal == MacroCalculator.Goal.BULK ? R.drawable.bg_pill_signal : R.drawable.bg_plate_card);
    }

    private void setStep(int step) {
        currentStep = step;
        step1.setVisibility(step == 1 ? View.VISIBLE : View.GONE);
        step2.setVisibility(step == 2 ? View.VISIBLE : View.GONE);
        step3.setVisibility(step == 3 ? View.VISIBLE : View.GONE);

        bar1.setBackgroundColor(getColor(R.color.kinetic_signal));
        bar2.setBackgroundColor(getColor(step >= 2 ? R.color.kinetic_signal : R.color.kinetic_hairline));
        bar3.setBackgroundColor(getColor(step >= 3 ? R.color.kinetic_signal : R.color.kinetic_hairline));

        if (step == 1) {
            tvStepLabel.setText("الخطوة 1 من 3 · بيانات جسمك");
            btnNext.setText("التالي: اختيار الهدف ◀");
        } else if (step == 2) {
            tvStepLabel.setText("الخطوة 2 من 3 · الهدف ومستوى النشاط");
            btnNext.setText("التالي: الإصابات والحساسية ◀");
        } else {
            tvStepLabel.setText("الخطوة 3 من 3 · تفضيلات السلامة");
            btnNext.setText("احفظ خطتي وابدأ الآن ✓");
        }
    }

    private void updateLivePreview() {
        int age = Math.max(13, Math.min(95, parseInt(etAge.getText().toString(), 25)));
        double weight = Math.max(35.0, Math.min(250.0, parseDouble(etWeight.getText().toString(), 80.0)));
        double height = Math.max(120.0, Math.min(230.0, parseDouble(etHeight.getText().toString(), 178.0)));

        MacroCalculator.Targets targets = MacroCalculator.calculate(
                selectedGender, age, weight, height, selectedActivity, selectedGoal
        );

        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.US);
        tvLiveCals.setText(nf.format(targets.calories) + " سعرة / يوم");
        tvLiveTdee.setText("الاحتياج " + nf.format(targets.tdee) + " · BMR " + nf.format(targets.bmr));
        tvLiveProt.setText("بروتين: " + targets.proteinG + " جم");
        tvLiveCarbs.setText("كارب: " + targets.carbsG + " جم");
        tvLiveFatWater.setText("دهون: " + targets.fatG + " جم");

        double hm = height / 100.0;
        double bmi = weight / (hm * hm);
        String bmiStatus = bmi < 18.5 ? "نحافة" : (bmi < 25 ? "وزن مثالي" : (bmi < 30 ? "وزن زائد" : "سمنة"));
        tvBmiHint.setText(String.format(Locale.US, "مؤشر كتلة الجسم BMI: %.1f (%s) · المياه اليومية: %s مل",
                bmi, bmiStatus, nf.format(targets.waterMl)));
    }

    private void saveProfileAndFinish() {
        String name = etName.getText().toString().trim();
        int age = Math.max(13, Math.min(95, parseInt(etAge.getText().toString(), 25)));
        double weight = Math.max(35.0, Math.min(250.0, parseDouble(etWeight.getText().toString(), 80.0)));
        double height = Math.max(120.0, Math.min(230.0, parseDouble(etHeight.getText().toString(), 178.0)));

        MacroCalculator.Targets targets = MacroCalculator.calculate(
                selectedGender, age, weight, height, selectedActivity, selectedGoal
        );

        UserProfileEntity profile = new UserProfileEntity();
        profile.id = "guest";
        profile.name = name.isEmpty() ? "بطل كينتيك" : name;
        profile.gender = selectedGender.name();
        profile.birthYear = Calendar.getInstance().get(Calendar.YEAR) - age;
        profile.weightKg = weight;
        profile.heightCm = height;
        profile.activityLevel = selectedActivity.name();
        profile.goal = selectedGoal.name();
        profile.injuriesCsv = String.join(",", selectedInjuries);
        profile.allergiesCsv = String.join(",", selectedAllergies);
        profile.dailyCalories = targets.calories;
        profile.dailyProteinG = targets.proteinG;
        profile.dailyCarbsG = targets.carbsG;
        profile.dailyFatG = targets.fatG;
        profile.dailyWaterMl = targets.waterMl;
        profile.onboardingDone = true;
        profile.isGuest = true;
        profile.updatedAt = System.currentTimeMillis();

        AppDatabase.IO.execute(() -> {
            AppDatabase.getInstance(this).kineticDao().upsertProfile(profile);
            WidgetRefresher.refreshAll(this);
            ApiClient.syncProfileToCloud(this, profile);
            runOnUiThread(() -> {
                Toast.makeText(this, "تم حفظ هدفك اليومي (" + targets.calories + " سعرة) ✓", Toast.LENGTH_SHORT).show();
                startActivity(new Intent(this, MainActivity.class));
                finish();
            });
        });
    }

    private int parseInt(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fallback; }
    }

    private double parseDouble(String s, double fallback) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return fallback; }
    }

    private static final class SimpleSeekListener implements SeekBar.OnSeekBarChangeListener {
        interface OnChange { void accept(int progress); }
        private final OnChange cb;
        SimpleSeekListener(OnChange cb) { this.cb = cb; }
        @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) { cb.accept(progress); }
        @Override public void onStartTrackingTouch(SeekBar seekBar) {}
        @Override public void onStopTrackingTouch(SeekBar seekBar) {}
    }
}
