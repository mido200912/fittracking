package com.kinetic.app.ui.today;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.KineticDao;
import com.kinetic.app.data.local.SeedCatalogLoader;
import com.kinetic.app.data.local.entity.BodyMetricEntity;
import com.kinetic.app.data.local.entity.FoodLogEntity;
import com.kinetic.app.data.local.entity.PlaylistEntity;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
import com.kinetic.app.data.local.entity.ScheduleEventEntity;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.data.local.entity.WaterLogEntity;
import com.kinetic.app.data.prefs.TokenStore;
import com.kinetic.app.ui.auth.AuthActivity;
import com.kinetic.app.ui.calendar.CalendarActivity;
import com.kinetic.app.ui.main.MainActivity;
import com.kinetic.app.ui.nutrition.QuickLogActivity;
import com.kinetic.app.ui.onboarding.OnboardingActivity;
import com.kinetic.app.ui.player.ActiveWorkoutActivity;
import com.kinetic.app.ui.progress.ProgressActivity;
import com.kinetic.app.ui.views.KineticArcView;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;
import com.kinetic.app.widget.WidgetRefresher;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class TodayFragment extends Fragment {
    private TextView tvGreeting, tvDate, tvStreak, tvCaloriesRem, tvCaloriesBreak;
    private TextView tvProtein, tvCarbs, tvFat, tvWater;
    private TextView tvLatestWeight, tvAccountStatus;
    private TextView tvFeaturedKicker, tvFeaturedTitle, tvFeaturedMeta;
    private ImageView ivFeaturedThumb;
    private ProgressBar pbProtein, pbCarbs, pbFat, pbWater;
    private KineticArcView arcView;
    private LinearLayout timelineContainer, foodLogsContainer;
    private View cardFeaturedWorkout;

    private String featuredPlaylistId = null;
    private boolean hasAnimatedEntrance = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_today, container, false);

        tvGreeting = root.findViewById(R.id.tv_greeting);
        tvDate = root.findViewById(R.id.tv_today_date);
        tvStreak = root.findViewById(R.id.tv_streak_count);
        tvCaloriesRem = root.findViewById(R.id.tv_calories_remaining);
        tvCaloriesBreak = root.findViewById(R.id.tv_calories_breakdown);
        tvProtein = root.findViewById(R.id.tv_protein_value);
        tvCarbs = root.findViewById(R.id.tv_carbs_value);
        tvFat = root.findViewById(R.id.tv_fat_value);
        tvWater = root.findViewById(R.id.tv_water_value);
        tvLatestWeight = root.findViewById(R.id.tv_latest_weight_shortcut);
        tvAccountStatus = root.findViewById(R.id.tv_account_status_shortcut);
        tvFeaturedKicker = root.findViewById(R.id.tv_featured_kicker);
        tvFeaturedTitle = root.findViewById(R.id.tv_featured_title);
        tvFeaturedMeta = root.findViewById(R.id.tv_featured_meta);
        ivFeaturedThumb = root.findViewById(R.id.iv_featured_workout_thumb);
        pbProtein = root.findViewById(R.id.pb_protein);
        pbCarbs = root.findViewById(R.id.pb_carbs);
        pbFat = root.findViewById(R.id.pb_fat);
        pbWater = root.findViewById(R.id.pb_water);
        arcView = root.findViewById(R.id.kinetic_arc_view);
        timelineContainer = root.findViewById(R.id.timeline_container);
        foodLogsContainer = root.findViewById(R.id.food_logs_container);
        cardFeaturedWorkout = root.findViewById(R.id.card_featured_workout);

        tvDate.setText(DateUtils.prettyTodayAr());

        View btnMeal = root.findViewById(R.id.btn_log_meal);
        View btnWater250 = root.findViewById(R.id.btn_water_250);
        View btnWater500 = root.findViewById(R.id.btn_water_500);
        View btnTopCal = root.findViewById(R.id.btn_top_calendar);
        View btnTopProg = root.findViewById(R.id.btn_top_progress);
        View btnTopProf = root.findViewById(R.id.btn_top_profile);
        View pillStreak = root.findViewById(R.id.pill_streak);
        View cardProg = root.findViewById(R.id.card_shortcut_progress);
        View cardAcc = root.findViewById(R.id.card_shortcut_account);
        View tvAddEvent = root.findViewById(R.id.tv_add_event_link);
        View tvAddMeal = root.findViewById(R.id.tv_add_meal_link);

        for (View v : new View[]{btnMeal, btnWater250, btnWater500, btnTopCal, btnTopProg,
                btnTopProf, pillStreak, cardFeaturedWorkout, cardProg, cardAcc}) {
            TactileTouchListener.attach(v);
        }

        btnMeal.setOnClickListener(v -> startActivity(new Intent(requireContext(), QuickLogActivity.class)));
        tvAddMeal.setOnClickListener(v -> startActivity(new Intent(requireContext(), QuickLogActivity.class)));
        btnTopCal.setOnClickListener(v -> startActivity(new Intent(requireContext(), CalendarActivity.class)));
        tvAddEvent.setOnClickListener(v -> startActivity(new Intent(requireContext(), CalendarActivity.class)));
        btnTopProg.setOnClickListener(v -> startActivity(new Intent(requireContext(), ProgressActivity.class)));
        pillStreak.setOnClickListener(v -> startActivity(new Intent(requireContext(), ProgressActivity.class)));
        cardProg.setOnClickListener(v -> startActivity(new Intent(requireContext(), ProgressActivity.class)));
        btnTopProf.setOnClickListener(v -> startActivity(new Intent(requireContext(), OnboardingActivity.class)));
        cardAcc.setOnClickListener(v -> startActivity(new Intent(requireContext(), AuthActivity.class)));

        cardFeaturedWorkout.setOnClickListener(v -> {
            KineticMotion.hapticTick(v);
            if (featuredPlaylistId != null) {
                Intent i = new Intent(requireContext(), ActiveWorkoutActivity.class);
                i.putExtra(ActiveWorkoutActivity.EXTRA_PLAYLIST_ID, featuredPlaylistId);
                startActivity(i);
            } else if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).switchTab(R.id.nav_coach);
            }
        });

        btnWater250.setOnClickListener(v -> addWater(v, 250));
        btnWater500.setOnClickListener(v -> addWater(v, 500));

        if (!hasAnimatedEntrance) {
            hasAnimatedEntrance = true;
            KineticMotion.staggerReveal(
                    root.findViewById(R.id.card_hero_fuel),
                    root.findViewById(R.id.card_hydration),
                    cardFeaturedWorkout
            );
        }

        return root;
    }

    private void addWater(View anchor, int amountMl) {
        KineticMotion.hapticTick(anchor);
        WaterLogEntity log = new WaterLogEntity();
        log.id = UUID.randomUUID().toString();
        log.logDate = DateUtils.today();
        log.amountMl = amountMl;
        log.loggedAt = System.currentTimeMillis();
        log.updatedAt = log.loggedAt;
        AppDatabase.IO.execute(() -> {
            AppDatabase.getInstance(requireContext()).kineticDao().upsertWaterLog(log);
            if (isAdded()) {
                requireActivity().runOnUiThread(() -> {
                    WidgetRefresher.refreshAll(requireContext());
                    Toast.makeText(getContext(), "تمت إضافة " + amountMl + " مل مياه", Toast.LENGTH_SHORT).show();
                    loadRealData();
                });
            }
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        loadRealData();
    }

    private void loadRealData() {
        if (!isAdded()) return;
        final String today = DateUtils.today();
        final TokenStore tokenStore = new TokenStore(requireContext());

        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(requireContext()).kineticDao();
            UserProfileEntity profile = dao.getProfile();
            int eatenCals = dao.getTotalCaloriesForDate(today);
            double eatenP = dao.getTotalProteinForDate(today);
            double eatenC = dao.getTotalCarbsForDate(today);
            double eatenF = dao.getTotalFatForDate(today);
            int waterMl = dao.getTotalWaterForDate(today);
            int streakDays = Math.max(dao.getLoggedFoodDaysCount(), dao.getTotalWorkoutSessionsCount());
            List<ScheduleEventEntity> events = dao.getScheduleForDate(today);
            List<FoodLogEntity> foodLogs = dao.getFoodLogsForDate(today);
            List<BodyMetricEntity> metrics = dao.getRecentBodyMetrics();

            List<PlaylistEntity> workoutPlaylists = dao.getPlaylistsByType("WORKOUT");
            PlaylistEntity featuredPl = workoutPlaylists.isEmpty() ? null : workoutPlaylists.get(0);
            int featuredCount = 0;
            String featuredThumbUrl = null;
            if (featuredPl != null) {
                List<PlaylistItemEntity> plItems = dao.getItemsForPlaylist(featuredPl.id);
                featuredCount = plItems.size();
                for (PlaylistItemEntity it : plItems) {
                    if (it.imageUrl != null && !it.imageUrl.isEmpty()) {
                        featuredThumbUrl = it.imageUrl;
                        break;
                    }
                    if (it.exerciseId != null && !it.exerciseId.isEmpty()) {
                        SeedCatalogLoader.ExerciseEntry ex = SeedCatalogLoader.findExerciseById(requireContext(), it.exerciseId);
                        if (ex != null && ex.imageUrls != null && !ex.imageUrls.isEmpty()) {
                            featuredThumbUrl = ex.imageUrls.get(0);
                            break;
                        }
                    }
                }
            }
            if (featuredThumbUrl == null) {
                List<SeedCatalogLoader.ExerciseEntry> allEx = SeedCatalogLoader.loadExercises(requireContext());
                if (!allEx.isEmpty() && allEx.get(0).imageUrls != null && !allEx.get(0).imageUrls.isEmpty()) {
                    featuredThumbUrl = allEx.get(0).imageUrls.get(0);
                }
            }

            final PlaylistEntity finalFeaturedPl = featuredPl;
            final int finalFeaturedCount = featuredCount;
            final String finalThumbUrl = featuredThumbUrl;

            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                NumberFormat nf = NumberFormat.getIntegerInstance(Locale.US);

                int targetCal = profile != null ? profile.dailyCalories : 2200;
                int targetP = profile != null ? profile.dailyProteinG : 150;
                int targetC = profile != null ? profile.dailyCarbsG : 240;
                int targetF = profile != null ? profile.dailyFatG : 65;
                int targetWater = profile != null ? profile.dailyWaterMl : 2600;

                if (profile != null && profile.name != null && !profile.name.isEmpty()) {
                    tvGreeting.setText("أهلاً، " + profile.name);
                } else {
                    tvGreeting.setText(R.string.app_name);
                }
                tvStreak.setText(String.valueOf(streakDays));

                int remaining = Math.max(0, targetCal - eatenCals);
                tvCaloriesRem.setText(nf.format(remaining));
                tvCaloriesBreak.setText(String.format(Locale.US, "أكلت %s من %s سعرة", nf.format(eatenCals), nf.format(targetCal)));
                arcView.setProgress(targetCal > 0 ? (float) eatenCals / targetCal : 0f);

                tvProtein.setText(String.format(Locale.US, "%d / %d جم", Math.round(eatenP), targetP));
                tvCarbs.setText(String.format(Locale.US, "%d / %d جم", Math.round(eatenC), targetC));
                tvFat.setText(String.format(Locale.US, "%d / %d جم", Math.round(eatenF), targetF));
                pbProtein.setProgress(percent(eatenP, targetP));
                pbCarbs.setProgress(percent(eatenC, targetC));
                pbFat.setProgress(percent(eatenF, targetF));

                tvWater.setText(String.format(Locale.US, "%s / %s مل", nf.format(waterMl), nf.format(targetWater)));
                pbWater.setProgress(percent(waterMl, targetWater));

                if (finalFeaturedPl != null) {
                    featuredPlaylistId = finalFeaturedPl.id;
                    tvFeaturedKicker.setText("قائمة التمرين الجاهزة");
                    tvFeaturedTitle.setText(finalFeaturedPl.title);
                    tvFeaturedMeta.setText(finalFeaturedCount + " تمارين · اضغط لبدء المشغّل ومؤقت الراحة");
                } else {
                    featuredPlaylistId = null;
                    tvFeaturedKicker.setText("ابدأ برنامجك الشخصي");
                    tvFeaturedTitle.setText("صمّم جدول تمارينك الآن");
                    tvFeaturedMeta.setText("قوائم تشغيل بالصور ومؤقت الراحة من تبويب المدرب");
                }
                if (finalThumbUrl != null) {
                    Glide.with(this).load(finalThumbUrl).centerCrop().into(ivFeaturedThumb);
                }

                if (!metrics.isEmpty()) {
                    tvLatestWeight.setText(String.format(Locale.US, "%.1f كجم", metrics.get(0).weightKg));
                } else if (profile != null) {
                    tvLatestWeight.setText(String.format(Locale.US, "%.1f كجم", profile.weightKg));
                } else {
                    tvLatestWeight.setText("سجّل وزنك");
                }

                if (tokenStore.isSignedIn()) {
                    String em = tokenStore.getEmail();
                    tvAccountStatus.setText(em != null ? em : "متصل ومتزامن");
                } else {
                    tvAccountStatus.setText("مفعّل محلياً — اضغط للربط");
                }

                renderSchedule(events);
                renderFoodLogs(foodLogs, dao);
            });
        });
    }

    private void renderSchedule(List<ScheduleEventEntity> events) {
        timelineContainer.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(requireContext());

        if (events.isEmpty()) {
            View empty = inf.inflate(R.layout.item_exercise_row, timelineContainer, false);
            ((TextView) empty.findViewById(R.id.tv_item_title)).setText("لا توجد مواعيد مضافة لليوم");
            ((TextView) empty.findViewById(R.id.tv_item_subtitle)).setText("أضف مواعيد الأكل والتمرين والمياه لتصلك تنبيهات وتظهر في الويدجت.");
            ((TextView) empty.findViewById(R.id.tv_item_tag)).setText("+ موعد");
            TactileTouchListener.attach(empty);
            empty.setOnClickListener(v -> startActivity(new Intent(requireContext(), CalendarActivity.class)));
            timelineContainer.addView(empty);
            return;
        }

        for (ScheduleEventEntity ev : events) {
            View row = inf.inflate(R.layout.item_timeline_row, timelineContainer, false);
            ((TextView) row.findViewById(R.id.tv_time)).setText(ev.scheduledTime);
            ((TextView) row.findViewById(R.id.tv_title)).setText(ev.title);
            ((TextView) row.findViewById(R.id.tv_meta)).setText(eventTypeAr(ev.eventType));
            TextView badge = row.findViewById(R.id.tv_action_badge);
            View dot = row.findViewById(R.id.node_dot);
            if (ev.completed) {
                badge.setText("تم ✓");
                dot.setBackgroundResource(R.drawable.bg_dot_done);
            } else {
                badge.setText("WORKOUT".equals(ev.eventType) ? "ابدأ ▶" : "تم؟");
                dot.setBackgroundResource(R.drawable.bg_dot_signal);
            }
            TactileTouchListener.attach(row);
            row.setOnClickListener(v -> {
                KineticMotion.hapticTick(v);
                if ("WORKOUT".equals(ev.eventType) && !ev.completed) {
                    Intent i = new Intent(requireContext(), ActiveWorkoutActivity.class);
                    i.putExtra(ActiveWorkoutActivity.EXTRA_EXERCISE_NAME, ev.title);
                    if (ev.playlistId != null && !ev.playlistId.isEmpty()) {
                        i.putExtra(ActiveWorkoutActivity.EXTRA_PLAYLIST_ID, ev.playlistId);
                    }
                    startActivity(i);
                } else {
                    AppDatabase.IO.execute(() -> {
                        AppDatabase.getInstance(requireContext()).kineticDao()
                                .setScheduleCompleted(ev.id, !ev.completed, System.currentTimeMillis());
                        if (isAdded()) {
                            requireActivity().runOnUiThread(() -> {
                                WidgetRefresher.refreshAll(requireContext());
                                loadRealData();
                            });
                        }
                    });
                }
            });
            timelineContainer.addView(row);
        }
    }

    private void renderFoodLogs(List<FoodLogEntity> logs, KineticDao dao) {
        foodLogsContainer.removeAllViews();
        LayoutInflater inf = LayoutInflater.from(requireContext());

        String[][] slots = {
                {"BREAKFAST", "الفطار"},
                {"LUNCH", "الغداء"},
                {"DINNER", "العشاء"},
                {"SNACK", "سناك"}
        };

        for (String[] pair : slots) {
            final String slotCode = pair[0];
            final String slotLabel = pair[1];
            View card = inf.inflate(R.layout.item_meal_slot_card, foodLogsContainer, false);
            TextView tvTitle = card.findViewById(R.id.tv_slot_title);
            TextView tvTotals = card.findViewById(R.id.tv_slot_totals);
            View btnAdd = card.findViewById(R.id.btn_slot_add);
            LinearLayout itemsBox = card.findViewById(R.id.slot_items_container);

            tvTitle.setText(slotLabel);
            TactileTouchListener.attach(btnAdd);
            btnAdd.setOnClickListener(v -> {
                Intent i = new Intent(requireContext(), QuickLogActivity.class);
                i.putExtra(QuickLogActivity.EXTRA_MEAL_SLOT, slotCode);
                startActivity(i);
            });

            int slotCals = 0;
            double slotProt = 0;
            int itemCount = 0;
            for (FoodLogEntity log : logs) {
                String code = (log.mealSlot != null && !log.mealSlot.isEmpty()) ? log.mealSlot : "LUNCH";
                if (!slotCode.equals(code)) continue;
                slotCals += log.calories;
                slotProt += log.proteinG;
                itemCount++;

                View row = inf.inflate(R.layout.item_exercise_row, itemsBox, false);
                ((TextView) row.findViewById(R.id.tv_item_title)).setText(log.foodName);
                ((TextView) row.findViewById(R.id.tv_item_subtitle)).setText(
                        String.format(Locale.US, "%d سعرة · بروتين %.0f جم · كارب %.0f جم · دهون %.0f جم",
                                log.calories, log.proteinG, log.carbsG, log.fatG));
                ((TextView) row.findViewById(R.id.tv_item_tag)).setText("حذف");
                TactileTouchListener.attach(row);
                row.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                        .setTitle("حذف الوجبة")
                        .setMessage("هل تريد حذف \"" + log.foodName + "\" من " + slotLabel + "؟")
                        .setPositiveButton("حذف", (d, w) -> AppDatabase.IO.execute(() -> {
                            dao.deleteFoodLog(log.id);
                            if (isAdded()) {
                                requireActivity().runOnUiThread(() -> {
                                    WidgetRefresher.refreshAll(requireContext());
                                    loadRealData();
                                });
                            }
                        }))
                        .setNegativeButton("إلغاء", null)
                        .show());
                itemsBox.addView(row);
            }

            if (itemCount == 0) {
                tvTotals.setText("اضغط + لتسجيل وجبة " + slotLabel);
                itemsBox.setVisibility(View.GONE);
            } else {
                tvTotals.setText(String.format(Locale.US, "%d سعرة · بروتين %.0f جم (%d صنف)",
                        slotCals, slotProt, itemCount));
                itemsBox.setVisibility(View.VISIBLE);
            }
            foodLogsContainer.addView(card);
        }
    }

    private String mealSlotAr(String slot) {
        if ("BREAKFAST".equals(slot)) return "فطار";
        if ("DINNER".equals(slot)) return "عشاء";
        if ("SNACK".equals(slot)) return "سناك";
        return "غداء";
    }

    private String eventTypeAr(String type) {
        if ("WORKOUT".equals(type)) return "تمرين";
        if ("WATER".equals(type)) return "مياه";
        if ("SUPPLEMENT".equals(type)) return "مكملات";
        return "وجبة";
    }

    private int percent(double value, int target) {
        if (target <= 0) return 0;
        return (int) Math.max(0, Math.min(100, Math.round((value * 100.0) / target)));
    }
}
