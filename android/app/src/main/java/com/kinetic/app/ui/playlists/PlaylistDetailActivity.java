package com.kinetic.app.ui.playlists;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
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
import com.kinetic.app.data.local.entity.ScheduleEventEntity;
import com.kinetic.app.data.remote.ApiClient;
import com.kinetic.app.reminders.AlarmScheduler;
import com.kinetic.app.ui.player.ActiveWorkoutActivity;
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

public class PlaylistDetailActivity extends AppCompatActivity {
    public static final String EXTRA_TITLE = "playlist_title";
    public static final String EXTRA_PLAYLIST_ID = "playlist_id";
    public static final String EXTRA_IMPORT_CODE = "import_code";

    private final List<PlaylistItemEntity> items = new ArrayList<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;
    private String playlistId;
    private String playlistTitle;
    private String playlistType = "WORKOUT";
    private TextView tvTitle, tvMeta, tvEmpty;
    private ImageView ivBanner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_playlist_detail);

        playlistTitle = getIntent().getStringExtra(EXTRA_TITLE);
        playlistId = getIntent().getStringExtra(EXTRA_PLAYLIST_ID);
        String autoImportCode = getIntent().getStringExtra(EXTRA_IMPORT_CODE);

        tvTitle = findViewById(R.id.tv_pl_title);
        tvMeta = findViewById(R.id.tv_pl_meta);
        tvEmpty = findViewById(R.id.tv_pl_empty);
        ivBanner = findViewById(R.id.iv_pl_detail_banner);

        if (playlistTitle != null && !playlistTitle.isEmpty()) {
            tvTitle.setText(playlistTitle);
        }

        View btnBack = findViewById(R.id.btn_back_pl_detail);
        View btnStart = findViewById(R.id.btn_pl_start);
        View btnShare = findViewById(R.id.btn_pl_share);
        View btnAddEx = findViewById(R.id.btn_pl_add_exercise);
        View btnSchedule = findViewById(R.id.btn_pl_schedule);
        View btnImport = findViewById(R.id.btn_import_code);
        EditText etImport = findViewById(R.id.et_import_code);

        for (View v : new View[]{btnBack, btnStart, btnShare, btnAddEx, btnSchedule, btnImport}) {
            TactileTouchListener.attach(v);
        }

        btnBack.setOnClickListener(v -> finish());

        RecyclerView rv = findViewById(R.id.rv_pl_items);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_exercise_photo_row, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                PlaylistItemEntity item = items.get(position);
                ImageView iv = holder.itemView.findViewById(R.id.iv_ex_thumb);
                TextView tvNameAr = holder.itemView.findViewById(R.id.tv_ex_name_ar);
                TextView tvNameEn = holder.itemView.findViewById(R.id.tv_ex_name_en);
                TextView tvMuscle = holder.itemView.findViewById(R.id.tv_ex_muscle);
                TextView tvEquip = holder.itemView.findViewById(R.id.tv_ex_equip);
                TextView btnAction = holder.itemView.findViewById(R.id.btn_add_ex_to_playlist);

                tvNameAr.setText((position + 1) + ". " + item.title);

                if ("EXERCISE".equals(item.itemType)) {
                    tvNameEn.setText(item.sets + " مجموعات × " + item.repsRange + " عدّة · راحة " + item.restSeconds + " ث");
                    tvMuscle.setText("تمرين #" + (position + 1));
                    tvEquip.setText(item.subtitle != null && !item.subtitle.isEmpty() ? item.subtitle : "مضبوط");
                    btnAction.setText("تشغيل ▶");
                } else if ("RESTAURANT".equals(item.itemType)) {
                    tvNameEn.setText(item.subtitle != null ? item.subtitle : "وجبة صحية مقترحة");
                    tvMuscle.setText(item.estimatedCalories + " سعرة");
                    tvEquip.setText(Math.round(item.estimatedProteinG) + " جم بروتين");
                    btnAction.setText("خريطة");
                } else {
                    tvNameEn.setText(item.subtitle != null && !item.subtitle.isEmpty() ? item.subtitle : "وجبة يومية");
                    tvMuscle.setText(item.estimatedCalories + " سعرة");
                    tvEquip.setText(Math.round(item.estimatedProteinG) + " جم بروتين");
                    btnAction.setText("+ سجّل");
                }

                String img = item.imageUrl;
                if ((img == null || img.isEmpty()) && item.exerciseId != null && !item.exerciseId.isEmpty()) {
                    SeedCatalogLoader.ExerciseEntry ex = SeedCatalogLoader.findExerciseById(PlaylistDetailActivity.this, item.exerciseId);
                    if (ex != null && ex.imageUrls != null && !ex.imageUrls.isEmpty()) {
                        img = ex.imageUrls.get(0);
                    }
                }
                if (img != null && !img.isEmpty()) {
                    Glide.with(holder.itemView.getContext()).load(img).centerCrop().into(iv);
                } else {
                    iv.setImageResource(R.drawable.ic_kinetic_logo);
                }

                TactileTouchListener.attach(holder.itemView);
                View.OnClickListener openHandler = v -> {
                    KineticMotion.hapticTick(v);
                    if ("RESTAURANT".equals(item.itemType)) {
                        String url = (item.mapsUrl != null && item.mapsUrl.startsWith("https://"))
                                ? item.mapsUrl
                                : "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(item.title);
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } else if ("MEAL".equals(item.itemType)) {
                        logMealItemToToday(item);
                    } else {
                        Intent i = new Intent(PlaylistDetailActivity.this, ActiveWorkoutActivity.class);
                        if (playlistId != null && !playlistId.isEmpty()) {
                            i.putExtra(ActiveWorkoutActivity.EXTRA_PLAYLIST_ID, playlistId);
                        }
                        i.putExtra(ActiveWorkoutActivity.EXTRA_START_INDEX, position);
                        if (item.exerciseId != null && !item.exerciseId.isEmpty()) {
                            i.putExtra(ActiveWorkoutActivity.EXTRA_EXERCISE_ID, item.exerciseId);
                        }
                        i.putExtra(ActiveWorkoutActivity.EXTRA_EXERCISE_NAME, item.title);
                        startActivity(i);
                    }
                };
                holder.itemView.setOnClickListener(openHandler);
                btnAction.setOnClickListener(openHandler);

                holder.itemView.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(PlaylistDetailActivity.this)
                            .setTitle("حذف من القائمة")
                            .setMessage("هل تريد حذف \"" + item.title + "\" من القائمة؟")
                            .setPositiveButton("حذف", (d, w) -> AppDatabase.IO.execute(() -> {
                                AppDatabase.getInstance(PlaylistDetailActivity.this).kineticDao().deletePlaylistItem(item.id);
                                loadPlaylistData();
                            }))
                            .setNegativeButton("إلغاء", null)
                            .show();
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return items.size();
            }
        };
        rv.setAdapter(adapter);

        btnStart.setOnClickListener(v -> {
            if (items.isEmpty()) {
                Toast.makeText(this, "القائمة فاضية — أضف تمارين الأول", Toast.LENGTH_SHORT).show();
                return;
            }
            if ("MEAL_PLAN".equals(playlistType)) {
                logMealItemToToday(items.get(0));
                return;
            }
            Intent i = new Intent(this, ActiveWorkoutActivity.class);
            if (playlistId != null && !playlistId.isEmpty()) {
                i.putExtra(ActiveWorkoutActivity.EXTRA_PLAYLIST_ID, playlistId);
            }
            startActivity(i);
        });

        btnAddEx.setOnClickListener(v -> showQuickPickExerciseDialog());

        btnSchedule.setOnClickListener(v -> {
            TimePickerDialog picker = new TimePickerDialog(this, (view, hourOfDay, minute) -> {
                String timeStr = String.format(Locale.US, "%02d:%02d", hourOfDay, minute);
                ScheduleEventEntity ev = new ScheduleEventEntity();
                ev.id = UUID.randomUUID().toString();
                ev.title = playlistTitle != null ? playlistTitle : "تمرين كينتيك";
                ev.scheduledDate = DateUtils.today();
                ev.scheduledTime = timeStr;
                ev.eventType = "MEAL_PLAN".equals(playlistType) ? "MEAL" : "WORKOUT";
                ev.playlistId = playlistId;
                ev.reminderEnabled = true;
                ev.updatedAt = System.currentTimeMillis();
                AlarmScheduler.scheduleDailyReminder(this, Math.abs(ev.id.hashCode()), ev.title, timeStr);
                AppDatabase.IO.execute(() -> {
                    AppDatabase.getInstance(this).kineticDao().upsertScheduleEvent(ev);
                    WidgetRefresher.refreshAll(this);
                    runOnUiThread(() -> Toast.makeText(this, "تم جدولة القائمة الساعة " + timeStr + " وتحديث الويدجت", Toast.LENGTH_SHORT).show());
                });
            }, 18, 0, true);
            picker.show();
        });

        btnShare.setOnClickListener(v -> {
            String fallbackText = "جرّب قائمة كينتيك: " + (playlistTitle != null ? playlistTitle : "قائمتي");
            if (playlistId != null && !playlistId.isEmpty()) {
                ApiClient.getService(this).sharePlaylist(playlistId).enqueue(new Callback<JsonObject>() {
                    @Override
                    public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                        String shareMsg = fallbackText;
                        if (response.isSuccessful() && response.body() != null && response.body().has("shareCode")) {
                            String code = response.body().get("shareCode").getAsString();
                            String url = response.body().has("shareUrl") ? response.body().get("shareUrl").getAsString() : "";
                            shareMsg = "جرّب قائمتي على كينتيك: " + playlistTitle + "\nكود الاستيراد: " + code + "\n" + url;
                        }
                        launchShareSheet(shareMsg);
                    }

                    @Override
                    public void onFailure(Call<JsonObject> call, Throwable t) {
                        launchShareSheet(fallbackText);
                    }
                });
            } else {
                launchShareSheet(fallbackText);
            }
        });

        btnImport.setOnClickListener(v -> {
            String code = etImport.getText().toString().trim().toUpperCase(Locale.US);
            if (code.isEmpty()) {
                Toast.makeText(this, "اكتب كود القائمة أولاً", Toast.LENGTH_SHORT).show();
                return;
            }
            performImport(code);
        });

        if (autoImportCode != null && !autoImportCode.isEmpty()) {
            etImport.setText(autoImportCode);
            performImport(autoImportCode);
        } else {
            loadPlaylistData();
        }
    }

    private void launchShareSheet(String text) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, text);
        startActivity(Intent.createChooser(send, "مشاركة القائمة"));
    }

    private void performImport(String code) {
        Toast.makeText(this, "جاري استيراد القائمة " + code + "...", Toast.LENGTH_SHORT).show();
        ApiClient.getService(this).importSharedPlaylist(code).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> response) {
                if (response.isSuccessful() && response.body() != null && response.body().has("playlist")) {
                    JsonObject pl = response.body().getAsJsonObject("playlist");
                    JsonArray itemsArr = response.body().has("items") ? response.body().getAsJsonArray("items") : new JsonArray();
                    saveImportedPlaylistLocally(pl, itemsArr);
                } else {
                    Toast.makeText(PlaylistDetailActivity.this, "الكود غير موجود أو منتهي", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                Toast.makeText(PlaylistDetailActivity.this, "تحقق من الاتصال بالإنترنت", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void saveImportedPlaylistLocally(JsonObject pl, JsonArray itemsArr) {
        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(this).kineticDao();
            long now = System.currentTimeMillis();
            PlaylistEntity pe = new PlaylistEntity();
            pe.id = pl.has("_id") ? pl.get("_id").getAsString() : UUID.randomUUID().toString();
            pe.type = pl.has("type") ? pl.get("type").getAsString() : "WORKOUT";
            pe.title = pl.has("title") ? pl.get("title").getAsString() : "قائمة مستوردة";
            pe.description = pl.has("description") && !pl.get("description").isJsonNull() ? pl.get("description").getAsString() : "";
            pe.source = "IMPORTED";
            pe.updatedAt = now;
            dao.upsertPlaylist(pe);

            List<PlaylistItemEntity> newItems = new ArrayList<>();
            int pos = 0;
            for (JsonElement el : itemsArr) {
                JsonObject o = el.getAsJsonObject();
                PlaylistItemEntity it = new PlaylistItemEntity();
                it.id = o.has("_id") ? o.get("_id").getAsString() : UUID.randomUUID().toString();
                it.playlistId = pe.id;
                it.position = pos++;
                it.itemType = o.has("itemType") ? o.get("itemType").getAsString() : "EXERCISE";
                it.exerciseId = o.has("exerciseId") && !o.get("exerciseId").isJsonNull() ? o.get("exerciseId").getAsString() : "";
                it.title = o.has("title") ? o.get("title").getAsString() : "";
                if (o.has("payload") && o.get("payload").isJsonObject()) {
                    JsonObject pay = o.getAsJsonObject("payload");
                    if (pay.has("sets")) it.sets = pay.get("sets").getAsInt();
                    if (pay.has("repsRange")) it.repsRange = pay.get("repsRange").getAsString();
                    if (pay.has("restSeconds")) it.restSeconds = pay.get("restSeconds").getAsInt();
                    if (pay.has("calories")) it.estimatedCalories = pay.get("calories").getAsInt();
                    if (pay.has("proteinG")) it.estimatedProteinG = pay.get("proteinG").getAsDouble();
                    if (pay.has("imageUrls") && pay.get("imageUrls").isJsonArray() && pay.getAsJsonArray("imageUrls").size() > 0) {
                        it.imageUrl = pay.getAsJsonArray("imageUrls").get(0).getAsString();
                    }
                }
                it.updatedAt = now;
                newItems.add(it);
            }
            dao.upsertPlaylistItems(newItems);
            playlistId = pe.id;
            playlistTitle = pe.title;
            runOnUiThread(() -> Toast.makeText(this, "تم استيراد القائمة بنجاح ✓", Toast.LENGTH_SHORT).show());
            loadPlaylistData();
        });
    }

    private void logMealItemToToday(PlaylistItemEntity item) {
        FoodLogEntity log = new FoodLogEntity();
        log.id = UUID.randomUUID().toString();
        log.logDate = DateUtils.today();
        log.mealSlot = "LUNCH";
        log.foodName = item.title;
        log.calories = Math.max(100, item.estimatedCalories);
        log.proteinG = item.estimatedProteinG;
        log.carbsG = 40;
        log.fatG = 12;
        log.updatedAt = System.currentTimeMillis();
        AppDatabase.IO.execute(() -> {
            AppDatabase.getInstance(this).kineticDao().upsertFoodLog(log);
            WidgetRefresher.refreshAll(this);
            runOnUiThread(() -> Toast.makeText(this, "تم تسجيل \"" + item.title + "\" في سجل اليوم ✓", Toast.LENGTH_SHORT).show());
        });
    }

    private void showQuickPickExerciseDialog() {
        List<SeedCatalogLoader.ExerciseEntry> catalog = SeedCatalogLoader.loadExercises(this);
        int limit = Math.min(40, catalog.size());
        String[] labels = new String[limit];
        for (int i = 0; i < limit; i++) {
            SeedCatalogLoader.ExerciseEntry e = catalog.get(i);
            String m = (e.primaryMuscles != null && !e.primaryMuscles.isEmpty())
                    ? SeedCatalogLoader.muscleLabelAr(e.primaryMuscles.get(0)) : "";
            labels[i] = e.nameAr + "  (" + m + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("اختر تمرين لإضافته للقائمة")
                .setItems(labels, (d, which) -> {
                    SeedCatalogLoader.ExerciseEntry ex = catalog.get(which);
                    AppDatabase.IO.execute(() -> {
                        KineticDao dao = AppDatabase.getInstance(this).kineticDao();
                        if (playlistId == null || playlistId.isEmpty()) {
                            PlaylistEntity p = new PlaylistEntity();
                            p.id = UUID.randomUUID().toString();
                            p.type = "WORKOUT";
                            p.title = playlistTitle != null ? playlistTitle : "تمرين مخصص";
                            p.description = "قائمة مخصصة";
                            p.source = "MANUAL";
                            p.updatedAt = System.currentTimeMillis();
                            dao.upsertPlaylist(p);
                            playlistId = p.id;
                        }
                        PlaylistItemEntity it = new PlaylistItemEntity();
                        it.id = UUID.randomUUID().toString();
                        it.playlistId = playlistId;
                        it.position = dao.getItemCountForPlaylist(playlistId);
                        it.itemType = "EXERCISE";
                        it.exerciseId = ex._id;
                        it.title = ex.nameAr;
                        it.subtitle = SeedCatalogLoader.equipmentLabelAr(ex.equipment);
                        it.imageUrl = (ex.imageUrls != null && !ex.imageUrls.isEmpty()) ? ex.imageUrls.get(0) : "";
                        it.sets = 3;
                        it.repsRange = "8-12";
                        it.restSeconds = 90;
                        it.updatedAt = System.currentTimeMillis();
                        dao.upsertPlaylistItem(it);
                        loadPlaylistData();
                    });
                })
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPlaylistData();
    }

    private void loadPlaylistData() {
        if (playlistId == null || playlistId.isEmpty()) {
            runOnUiThread(() -> {
                tvEmpty.setVisibility(View.VISIBLE);
                tvMeta.setText("0 عناصر · متاح أوفلاين");
            });
            return;
        }
        AppDatabase.IO.execute(() -> {
            PlaylistEntity pl = AppDatabase.getInstance(this).kineticDao().getPlaylistById(playlistId);
            List<PlaylistItemEntity> loaded = AppDatabase.getInstance(this).kineticDao().getItemsForPlaylist(playlistId);
            String bannerUrl = null;
            for (PlaylistItemEntity it : loaded) {
                if (it.imageUrl != null && !it.imageUrl.isEmpty()) {
                    bannerUrl = it.imageUrl;
                    break;
                }
                if (it.exerciseId != null && !it.exerciseId.isEmpty()) {
                    SeedCatalogLoader.ExerciseEntry ex = SeedCatalogLoader.findExerciseById(this, it.exerciseId);
                    if (ex != null && ex.imageUrls != null && !ex.imageUrls.isEmpty()) {
                        bannerUrl = ex.imageUrls.get(0);
                        break;
                    }
                }
            }
            final String finalBanner = bannerUrl;
            runOnUiThread(() -> {
                if (pl != null) {
                    playlistType = pl.type;
                    if (pl.title != null && !pl.title.isEmpty()) {
                        playlistTitle = pl.title;
                        tvTitle.setText(pl.title);
                    }
                }
                if (finalBanner != null) {
                    Glide.with(this).load(finalBanner).centerCrop().into(ivBanner);
                }
                items.clear();
                items.addAll(loaded);
                adapter.notifyDataSetChanged();
                tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                String typeLabel = "RESTAURANT".equals(playlistType) ? "مطاعم"
                        : ("MEAL_PLAN".equals(playlistType) ? "وجبات" : "تمارين");
                tvMeta.setText(items.size() + " " + typeLabel + " · متاح أوفلاين · اضغط مطولاً لحذف عنصر");
            });
        });
    }
}
