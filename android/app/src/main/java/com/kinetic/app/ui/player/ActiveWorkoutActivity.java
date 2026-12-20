package com.kinetic.app.ui.player;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.os.Vibrator;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.google.gson.JsonObject;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.SeedCatalogLoader;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
import com.kinetic.app.data.local.entity.WorkoutSetLogEntity;
import com.kinetic.app.data.remote.ApiClient;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.RestTimerRingView;
import com.kinetic.app.ui.views.TactileTouchListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ActiveWorkoutActivity extends AppCompatActivity {
    public static final String EXTRA_EXERCISE_NAME = "exercise_name";
    public static final String EXTRA_EXERCISE_ID = "exercise_id";
    public static final String EXTRA_PLAYLIST_ID = "playlist_id";
    public static final String EXTRA_START_INDEX = "start_index";

    private final List<SeedCatalogLoader.ExerciseEntry> queue = new ArrayList<>();
    private final List<String> loggedSetsThisExercise = new ArrayList<>();
    private final String sessionId = UUID.randomUUID().toString();
    private final long sessionStartMs = System.currentTimeMillis();
    private final Handler frameHandler = new Handler(Looper.getMainLooper());

    private int currentIndex = 0;
    private int currentSetNumber = 1;
    private int currentFrame = 0;
    private int totalSetsCompleted = 0;
    private double totalVolumeKg = 0.0;
    private int restDurationSec = 90;
    private long remainingMs = 90_000L;

    private CountDownTimer timer;
    private Runnable frameLoop;

    private ImageView ivStage;
    private RestTimerRingView restRing;
    private TextView tvBadge, tvName, tvMeta, tvOverload, tvSetCounter, tvLoggedStrip, tvTimer, tvInstructions, tvUpNextHeader;
    private EditText etWeight, etReps;
    private LinearLayout upNextContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_active_workout);

        ivStage = findViewById(R.id.iv_exercise_stage);
        restRing = findViewById(R.id.rest_timer_ring);
        tvBadge = findViewById(R.id.tv_stage_badge);
        tvName = findViewById(R.id.tv_player_exercise_name);
        tvMeta = findViewById(R.id.tv_player_exercise_meta);
        tvOverload = findViewById(R.id.tv_overload_hint);
        tvSetCounter = findViewById(R.id.tv_set_counter);
        tvLoggedStrip = findViewById(R.id.tv_logged_sets_strip);
        tvTimer = findViewById(R.id.tv_rest_timer);
        tvInstructions = findViewById(R.id.tv_instructions);
        tvUpNextHeader = findViewById(R.id.tv_up_next_header);
        etWeight = findViewById(R.id.et_set_weight);
        etReps = findViewById(R.id.et_set_reps);
        upNextContainer = findViewById(R.id.up_next_container);

        View btnBack = findViewById(R.id.btn_back_player);
        View btnVideo = findViewById(R.id.btn_open_video);
        View btnLogSet = findViewById(R.id.btn_log_set);
        View btnStartTimer = findViewById(R.id.btn_start_timer);
        View btnMinus15 = findViewById(R.id.btn_timer_minus15);
        View btnPlus15 = findViewById(R.id.btn_timer_plus15);
        View btnSwap = findViewById(R.id.btn_swap_exercise);
        View btnNext = findViewById(R.id.btn_next_exercise);
        View btnFinish = findViewById(R.id.btn_finish_workout);

        for (View v : new View[]{btnBack, btnVideo, btnLogSet, btnStartTimer, btnMinus15, btnPlus15, btnSwap, btnNext, btnFinish}) {
            TactileTouchListener.attach(v);
        }

        btnBack.setOnClickListener(v -> finish());

        String playlistId = getIntent().getStringExtra(EXTRA_PLAYLIST_ID);
        String singleExId = getIntent().getStringExtra(EXTRA_EXERCISE_ID);
        int requestedStartIdx = getIntent().getIntExtra(EXTRA_START_INDEX, 0);

        if (playlistId != null && !playlistId.isEmpty()) {
            AppDatabase.IO.execute(() -> {
                List<PlaylistItemEntity> items = AppDatabase.getInstance(this)
                        .kineticDao().getItemsForPlaylist(playlistId);
                for (PlaylistItemEntity item : items) {
                    SeedCatalogLoader.ExerciseEntry ex = SeedCatalogLoader.findExerciseById(this, item.exerciseId);
                    if (ex != null) queue.add(ex);
                }
                if (queue.isEmpty()) {
                    List<SeedCatalogLoader.ExerciseEntry> all = SeedCatalogLoader.loadExercises(this);
                    queue.addAll(all.subList(0, Math.min(6, all.size())));
                }
                currentIndex = Math.max(0, Math.min(requestedStartIdx, queue.size() - 1));
                runOnUiThread(this::bindCurrentExercise);
            });
        } else {
            List<SeedCatalogLoader.ExerciseEntry> all = SeedCatalogLoader.loadExercises(this);
            if (singleExId != null) {
                SeedCatalogLoader.ExerciseEntry picked = SeedCatalogLoader.findExerciseById(this, singleExId);
                if (picked != null) queue.add(picked);
            }
            if (queue.isEmpty() && !all.isEmpty()) {
                queue.addAll(all.subList(0, Math.min(6, all.size())));
            }
            bindCurrentExercise();
        }

        btnVideo.setOnClickListener(v -> {
            if (queue.isEmpty()) return;
            SeedCatalogLoader.ExerciseEntry ex = queue.get(currentIndex);
            String url = (ex.youtubeVideoId != null && !ex.youtubeVideoId.isEmpty())
                    ? "https://www.youtube.com/watch?v=" + ex.youtubeVideoId
                    : "https://www.youtube.com/results?search_query=" + Uri.encode(ex.nameEn + " exercise proper form");
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        });

        btnLogSet.setOnClickListener(v -> logCurrentSet(v));
        btnStartTimer.setOnClickListener(v -> startRestTimer(restDurationSec * 1000L));
        btnMinus15.setOnClickListener(v -> {
            restDurationSec = Math.max(15, restDurationSec - 15);
            startRestTimer(Math.max(15_000L, remainingMs - 15_000L));
        });
        btnPlus15.setOnClickListener(v -> {
            restDurationSec = Math.min(300, restDurationSec + 15);
            startRestTimer(remainingMs + 15_000L);
        });
        btnSwap.setOnClickListener(v -> swapCurrentExercise());
        btnNext.setOnClickListener(v -> {
            if (queue.size() > 1) {
                currentIndex = (currentIndex + 1) % queue.size();
                resetForNewExercise();
                bindCurrentExercise();
            }
        });
        btnFinish.setOnClickListener(v -> showWorkoutSummaryDialog());
    }

    private void resetForNewExercise() {
        currentSetNumber = 1;
        loggedSetsThisExercise.clear();
        tvLoggedStrip.setVisibility(View.GONE);
    }

    private void bindCurrentExercise() {
        if (queue.isEmpty()) return;
        SeedCatalogLoader.ExerciseEntry ex = queue.get(currentIndex);
        tvBadge.setText((currentIndex + 1) + " / " + queue.size());
        tvName.setText(ex.nameAr != null ? ex.nameAr : ex.nameEn);
        String muscle = (ex.primaryMuscles != null && !ex.primaryMuscles.isEmpty())
                ? SeedCatalogLoader.muscleLabelAr(ex.primaryMuscles.get(0)) : "جسم كامل";
        tvMeta.setText(muscle + " · " + SeedCatalogLoader.equipmentLabelAr(ex.equipment) + " · " + (ex.nameEn != null ? ex.nameEn : ""));
        tvSetCounter.setText("المجموعة " + currentSetNumber);

        List<String> steps = (ex.instructionsAr != null && !ex.instructionsAr.isEmpty()) ? ex.instructionsAr : ex.instructionsEn;
        if (steps != null && !steps.isEmpty()) {
            StringBuilder sb = new StringBuilder("طريقة الأداء الصحيحة:\n");
            for (int i = 0; i < steps.size(); i++) {
                sb.append(i + 1).append(". ").append(steps.get(i)).append(i < steps.size() - 1 ? "\n" : "");
            }
            tvInstructions.setText(sb.toString());
        } else {
            tvInstructions.setText("حافظ على ثبات الظهر والتحكم الكامل في النزول والصعود.");
        }

        // Progressive Overload from Room
        AppDatabase.IO.execute(() -> {
            WorkoutSetLogEntity last = AppDatabase.getInstance(this).kineticDao().getLatestSetForExercise(ex._id);
            runOnUiThread(() -> {
                if (last != null) {
                    double targetW = last.weightKg + 2.5;
                    tvOverload.setText(String.format(Locale.US,
                            "آخر مرة: %.1f كجم × %d عدّة — جرّب النهارده %.1f كجم أو %d عدّة",
                            last.weightKg, last.reps, targetW, last.reps + 1));
                    etWeight.setText(String.format(Locale.US, "%.1f", last.weightKg));
                    etReps.setText(String.valueOf(last.reps));
                } else {
                    tvOverload.setText("أول مرة تسجّل هذا التمرين — ابدأ بوزن مناسب وتدرّج أسبوعياً");
                }
            });
        });

        startFrameAnimation(ex.imageUrls);
        renderUpNextQueue();
    }

    private void renderUpNextQueue() {
        upNextContainer.removeAllViews();
        if (queue.size() <= 1) {
            tvUpNextHeader.setVisibility(View.GONE);
            return;
        }
        tvUpNextHeader.setVisibility(View.VISIBLE);
        LayoutInflater inf = LayoutInflater.from(this);
        int shown = 0;
        for (int offset = 1; offset < queue.size() && shown < 3; offset++) {
            final int targetIdx = (currentIndex + offset) % queue.size();
            SeedCatalogLoader.ExerciseEntry nextEx = queue.get(targetIdx);
            View row = inf.inflate(R.layout.item_exercise_row, upNextContainer, false);
            ((TextView) row.findViewById(R.id.tv_item_title)).setText((targetIdx + 1) + ". " + nextEx.nameAr);
            String m = (nextEx.primaryMuscles != null && !nextEx.primaryMuscles.isEmpty())
                    ? SeedCatalogLoader.muscleLabelAr(nextEx.primaryMuscles.get(0)) : "";
            ((TextView) row.findViewById(R.id.tv_item_subtitle)).setText(m + " · " + SeedCatalogLoader.equipmentLabelAr(nextEx.equipment));
            ((TextView) row.findViewById(R.id.tv_item_tag)).setText("التالي");
            TactileTouchListener.attach(row);
            row.setOnClickListener(v -> {
                currentIndex = targetIdx;
                resetForNewExercise();
                bindCurrentExercise();
            });
            upNextContainer.addView(row);
            shown++;
        }
    }

    private void startFrameAnimation(List<String> urls) {
        if (frameLoop != null) frameHandler.removeCallbacks(frameLoop);
        if (urls == null || urls.isEmpty()) return;
        currentFrame = 0;
        Glide.with(this).load(urls.get(0)).centerCrop().into(ivStage);
        if (urls.size() > 1) {
            frameLoop = new Runnable() {
                @Override
                public void run() {
                    currentFrame = (currentFrame + 1) % urls.size();
                    if (!isDestroyed() && !isFinishing()) {
                        Glide.with(ActiveWorkoutActivity.this).load(urls.get(currentFrame)).centerCrop().into(ivStage);
                        frameHandler.postDelayed(this, 1150);
                    }
                }
            };
            frameHandler.postDelayed(frameLoop, 1150);
        }
    }

    private void logCurrentSet(View anchor) {
        if (queue.isEmpty()) return;
        SeedCatalogLoader.ExerciseEntry ex = queue.get(currentIndex);
        double weight = parseDouble(etWeight.getText().toString(), 20.0);
        int reps = parseInt(etReps.getText().toString(), 10);
        if (reps <= 0) {
            Toast.makeText(this, "أدخل عدد العدّات", Toast.LENGTH_SHORT).show();
            return;
        }
        KineticMotion.hapticTick(anchor);

        WorkoutSetLogEntity set = new WorkoutSetLogEntity();
        set.id = UUID.randomUUID().toString();
        set.sessionId = sessionId;
        set.exerciseId = ex._id;
        set.setNumber = currentSetNumber;
        set.weightKg = weight;
        set.reps = reps;
        set.completed = true;
        set.loggedAt = System.currentTimeMillis();

        AppDatabase.IO.execute(() -> {
            AppDatabase.getInstance(this).kineticDao().upsertWorkoutSetLog(set);
            runOnUiThread(() -> {
                totalSetsCompleted++;
                totalVolumeKg += (weight * reps);
                loggedSetsThisExercise.add(String.format(Locale.US, "م%d: %.0fكجم×%d ✓", currentSetNumber, weight, reps));
                tvLoggedStrip.setVisibility(View.VISIBLE);
                tvLoggedStrip.setText(String.join("   ", loggedSetsThisExercise));
                currentSetNumber++;
                tvSetCounter.setText("المجموعة " + currentSetNumber);
                Toast.makeText(this, "تم تسجيل المجموعة — ابدأ الراحة", Toast.LENGTH_SHORT).show();
                startRestTimer(restDurationSec * 1000L);
            });
        });
    }

    private void swapCurrentExercise() {
        if (queue.isEmpty()) return;
        SeedCatalogLoader.ExerciseEntry cur = queue.get(currentIndex);
        Toast.makeText(this, "جاري اختيار تمرين بديل مناسب...", Toast.LENGTH_SHORT).show();

        JsonObject body = new JsonObject();
        body.addProperty("exerciseId", cur._id);
        body.addProperty("reason", "تغيير التمرين لبديل مناسب لنفس العضلة");
        body.addProperty("lang", "ar");

        ApiClient.getService(this).swapExercise(body).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                if (res.isSuccessful() && res.body() != null && res.body().has("exercise")) {
                    JsonObject rep = res.body().getAsJsonObject("exercise");
                    String newId = rep.has("_id") ? rep.get("_id").getAsString() : null;
                    SeedCatalogLoader.ExerciseEntry matched = SeedCatalogLoader.findExerciseById(ActiveWorkoutActivity.this, newId);
                    if (matched != null) {
                        queue.set(currentIndex, matched);
                        resetForNewExercise();
                        bindCurrentExercise();
                        Toast.makeText(ActiveWorkoutActivity.this, "تم التبديل إلى: " + matched.nameAr, Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
                offlineSameMuscleSwap(cur);
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                offlineSameMuscleSwap(cur);
            }
        });
    }

    private void offlineSameMuscleSwap(SeedCatalogLoader.ExerciseEntry cur) {
        String targetMuscle = (cur.primaryMuscles != null && !cur.primaryMuscles.isEmpty()) ? cur.primaryMuscles.get(0) : "";
        List<SeedCatalogLoader.ExerciseEntry> all = SeedCatalogLoader.loadExercises(this);
        for (SeedCatalogLoader.ExerciseEntry alt : all) {
            if (!alt._id.equals(cur._id) && alt.primaryMuscles != null && alt.primaryMuscles.contains(targetMuscle)) {
                queue.set(currentIndex, alt);
                resetForNewExercise();
                bindCurrentExercise();
                Toast.makeText(this, "تم التبديل إلى: " + alt.nameAr, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        Toast.makeText(this, "لا يوجد بديل آخر لهذه العضلة", Toast.LENGTH_SHORT).show();
    }

    private void startRestTimer(long durationMs) {
        if (timer != null) timer.cancel();
        final long totalMs = Math.max(1000L, durationMs);
        remainingMs = totalMs;
        restRing.setProgress(1f);
        timer = new CountDownTimer(totalMs, 250) {
            @Override
            public void onTick(long ms) {
                remainingMs = ms;
                long sec = (ms + 999) / 1000;
                tvTimer.setText(String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60));
                restRing.setProgress((float) ms / (float) totalMs);
            }

            @Override
            public void onFinish() {
                remainingMs = 0;
                tvTimer.setText("جاهز!");
                restRing.setProgress(0f);
                try {
                    Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                    if (vib != null) vib.vibrate(250);
                } catch (Exception ignored) {}
            }
        }.start();
    }

    private void showWorkoutSummaryDialog() {
        long minutes = Math.max(1, (System.currentTimeMillis() - sessionStartMs) / 60_000L);
        String msg = String.format(Locale.US,
                "مدة الجلسة: %d دقيقة\nعدد المجموعات المسجّلة: %d\nإجمالي الأوزان المرفوعة: %.0f كجم\n\nعاش يا بطل! كل أرقامك اتحفظت في سجل التقدم.",
                minutes, totalSetsCompleted, totalVolumeKg);
        new AlertDialog.Builder(this)
                .setTitle("ملخص التمرينة")
                .setMessage(msg)
                .setPositiveButton("إنهاء وحفظ ✓", (d, w) -> finish())
                .setNegativeButton("استمرار", null)
                .show();
    }

    private int parseInt(String s, int fb) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fb; }
    }

    private double parseDouble(String s, double fb) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return fb; }
    }

    @Override
    protected void onDestroy() {
        if (timer != null) timer.cancel();
        if (frameLoop != null) frameHandler.removeCallbacks(frameLoop);
        super.onDestroy();
    }
}
