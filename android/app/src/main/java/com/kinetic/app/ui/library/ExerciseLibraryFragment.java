package com.kinetic.app.ui.library;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.KineticDao;
import com.kinetic.app.data.local.SeedCatalogLoader;
import com.kinetic.app.data.local.entity.PlaylistEntity;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
import com.kinetic.app.ui.player.ActiveWorkoutActivity;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class ExerciseLibraryFragment extends Fragment {
    private static final String[][] MUSCLES = {
            {"", "الكل"},
            {"chest", "صدر"},
            {"back", "ظهر"},
            {"shoulders", "أكتاف"},
            {"quadriceps", "رجلين"},
            {"hamstrings", "خلفيات"},
            {"glutes", "أرداف"},
            {"biceps", "بايسبس"},
            {"triceps", "ترايسبس"},
            {"abdominals", "بطن"},
            {"calves", "سمانة"},
            {"forearms", "سواعد"},
    };

    private List<SeedCatalogLoader.ExerciseEntry> allExercises = new ArrayList<>();
    private final List<SeedCatalogLoader.ExerciseEntry> filtered = new ArrayList<>();
    private String selectedMuscle = "";
    private String searchQuery = "";
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;
    private TextView tvCount;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_library, container, false);

        EditText etSearch = root.findViewById(R.id.et_search_exercises);
        ChipGroup chipGroup = root.findViewById(R.id.chip_group_muscles);
        RecyclerView rv = root.findViewById(R.id.rv_exercises);
        tvCount = root.findViewById(R.id.tv_library_count);

        for (int i = 0; i < MUSCLES.length; i++) {
            final String key = MUSCLES[i][0];
            Chip chip = new Chip(requireContext());
            chip.setText(MUSCLES[i][1]);
            chip.setCheckable(true);
            chip.setCheckedIconVisible(false);
            chip.setChipBackgroundColorResource(R.color.chip_bg_selector);
            chip.setTextColor(getResources().getColorStateList(R.color.chip_text_selector, null));
            chip.setChipStrokeWidth(1f);
            chip.setChipStrokeColorResource(R.color.kinetic_hairline);
            chip.setId(View.generateViewId());
            if (i == 0) chip.setChecked(true);
            chip.setOnClickListener(v -> {
                selectedMuscle = key;
                applyFilter();
            });
            chipGroup.addView(chip);
        }

        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_exercise_photo_row, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                SeedCatalogLoader.ExerciseEntry ex = filtered.get(position);
                ImageView iv = holder.itemView.findViewById(R.id.iv_ex_thumb);
                ((TextView) holder.itemView.findViewById(R.id.tv_ex_name_ar)).setText(ex.nameAr);
                ((TextView) holder.itemView.findViewById(R.id.tv_ex_name_en)).setText(ex.nameEn);
                String muscle = (ex.primaryMuscles != null && !ex.primaryMuscles.isEmpty()) ? ex.primaryMuscles.get(0) : "";
                ((TextView) holder.itemView.findViewById(R.id.tv_ex_muscle)).setText(SeedCatalogLoader.muscleLabelAr(muscle));
                ((TextView) holder.itemView.findViewById(R.id.tv_ex_equip)).setText(SeedCatalogLoader.equipmentLabelAr(ex.equipment));

                if (ex.imageUrls != null && !ex.imageUrls.isEmpty()) {
                    Glide.with(holder.itemView.getContext()).load(ex.imageUrls.get(0)).centerCrop().into(iv);
                } else {
                    iv.setImageDrawable(null);
                }

                View btnAddPl = holder.itemView.findViewById(R.id.btn_add_ex_to_playlist);
                TactileTouchListener.attach(btnAddPl);
                btnAddPl.setOnClickListener(v -> {
                    KineticMotion.hapticTick(v);
                    showAddToPlaylistDialog(ex);
                });

                TactileTouchListener.attach(holder.itemView);
                holder.itemView.setOnClickListener(v -> showExercisePreviewSheet(ex));
            }

            @Override
            public int getItemCount() {
                return filtered.size();
            }
        };
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().trim().toLowerCase(Locale.ROOT);
                applyFilter();
            }
        });

        AppDatabase.IO.execute(() -> {
            List<SeedCatalogLoader.ExerciseEntry> loaded = SeedCatalogLoader.loadExercises(requireContext());
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                allExercises = loaded;
                applyFilter();
            });
        });

        return root;
    }

    private void applyFilter() {
        filtered.clear();
        for (SeedCatalogLoader.ExerciseEntry ex : allExercises) {
            boolean matchesMuscle = selectedMuscle.isEmpty() ||
                    (ex.primaryMuscles != null && ex.primaryMuscles.contains(selectedMuscle));
            boolean matchesQuery = searchQuery.isEmpty() ||
                    (ex.nameAr != null && ex.nameAr.toLowerCase(Locale.ROOT).contains(searchQuery)) ||
                    (ex.nameEn != null && ex.nameEn.toLowerCase(Locale.ROOT).contains(searchQuery)) ||
                    (ex.equipment != null && ex.equipment.toLowerCase(Locale.ROOT).contains(searchQuery));
            if (matchesMuscle && matchesQuery) {
                filtered.add(ex);
            }
        }
        if (tvCount != null) tvCount.setText(filtered.size() + " تمرين");
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void showAddToPlaylistDialog(SeedCatalogLoader.ExerciseEntry ex) {
        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(requireContext()).kineticDao();
            List<PlaylistEntity> playlists = dao.getPlaylistsByType("WORKOUT");
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                String[] names = new String[playlists.size() + 1];
                for (int i = 0; i < playlists.size(); i++) names[i] = playlists.get(i).title;
                names[playlists.size()] = "+ إنشاء قائمة تمارين جديدة";

                new AlertDialog.Builder(requireContext())
                        .setTitle("أضف \"" + ex.nameAr + "\" إلى:")
                        .setItems(names, (d, which) -> {
                            if (which == playlists.size()) {
                                promptNewPlaylistAndAdd(ex);
                            } else {
                                addExerciseToPlaylist(playlists.get(which).id, playlists.get(which).title, ex);
                            }
                        })
                        .show();
            });
        });
    }

    private void promptNewPlaylistAndAdd(SeedCatalogLoader.ExerciseEntry ex) {
        EditText input = new EditText(requireContext());
        input.setHint("اسم القائمة (مثال: يوم صدر وأكتاف)");
        input.setPadding(48, 32, 48, 24);
        new AlertDialog.Builder(requireContext())
                .setTitle("قائمة تمارين جديدة")
                .setView(input)
                .setPositiveButton("إنشاء وإضافة", (d, w) -> {
                    String title = input.getText().toString().trim();
                    if (title.isEmpty()) title = "قائمة تمارين جديدة";
                    String finalTitle = title;
                    PlaylistEntity p = new PlaylistEntity();
                    p.id = UUID.randomUUID().toString();
                    p.type = "WORKOUT";
                    p.title = finalTitle;
                    p.description = "قائمة مخصصة من المكتبة";
                    p.source = "MANUAL";
                    p.updatedAt = System.currentTimeMillis();
                    AppDatabase.IO.execute(() -> {
                        AppDatabase.getInstance(requireContext()).kineticDao().upsertPlaylist(p);
                        addExerciseToPlaylist(p.id, finalTitle, ex);
                    });
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void addExerciseToPlaylist(String playlistId, String playlistTitle, SeedCatalogLoader.ExerciseEntry ex) {
        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(requireContext()).kineticDao();
            int pos = dao.getItemCountForPlaylist(playlistId);
            PlaylistItemEntity item = new PlaylistItemEntity();
            item.id = UUID.randomUUID().toString();
            item.playlistId = playlistId;
            item.position = pos;
            item.itemType = "EXERCISE";
            item.exerciseId = ex._id;
            item.title = ex.nameAr;
            item.subtitle = SeedCatalogLoader.equipmentLabelAr(ex.equipment);
            item.imageUrl = (ex.imageUrls != null && !ex.imageUrls.isEmpty()) ? ex.imageUrls.get(0) : "";
            item.sets = 3;
            item.repsRange = "8-12";
            item.restSeconds = 90;
            item.updatedAt = System.currentTimeMillis();
            dao.upsertPlaylistItem(item);
            if (isAdded()) {
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(getContext(), "تمت إضافة " + ex.nameAr + " إلى " + playlistTitle, Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void showExercisePreviewSheet(SeedCatalogLoader.ExerciseEntry ex) {
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.bottom_sheet_exercise_detail, null);
        dialog.setContentView(view);

        ImageView iv = view.findViewById(R.id.iv_sheet_ex_photo);
        TextView tvTitle = view.findViewById(R.id.tv_sheet_ex_title);
        TextView tvMeta = view.findViewById(R.id.tv_sheet_ex_meta);
        TextView tvSteps = view.findViewById(R.id.tv_sheet_ex_steps);
        View btnVideo = view.findViewById(R.id.btn_sheet_video);
        View btnStart = view.findViewById(R.id.btn_sheet_start);
        View btnAdd = view.findViewById(R.id.btn_sheet_add_pl);

        tvTitle.setText(ex.nameAr);
        String muscle = (ex.primaryMuscles != null && !ex.primaryMuscles.isEmpty())
                ? SeedCatalogLoader.muscleLabelAr(ex.primaryMuscles.get(0)) : "جسم كامل";
        tvMeta.setText(muscle + " · " + SeedCatalogLoader.equipmentLabelAr(ex.equipment) + " · " + ex.nameEn);

        List<String> steps = (ex.instructionsAr != null && !ex.instructionsAr.isEmpty()) ? ex.instructionsAr : ex.instructionsEn;
        if (steps != null && !steps.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(4, steps.size()); i++) {
                sb.append(i + 1).append(". ").append(steps.get(i)).append(i < Math.min(4, steps.size()) - 1 ? "\n" : "");
            }
            tvSteps.setText(sb.toString());
        } else {
            tvSteps.setText("حافظ على ثبات الظهر والتحكم في الأداء طوال الحركة.");
        }

        Handler handler = new Handler(Looper.getMainLooper());
        Runnable[] loop = new Runnable[1];
        if (ex.imageUrls != null && !ex.imageUrls.isEmpty()) {
            Glide.with(requireContext()).load(ex.imageUrls.get(0)).centerCrop().into(iv);
            if (ex.imageUrls.size() > 1) {
                final int[] idx = {0};
                loop[0] = () -> {
                    if (!dialog.isShowing() || !isAdded()) return;
                    idx[0] = (idx[0] + 1) % ex.imageUrls.size();
                    Glide.with(requireContext()).load(ex.imageUrls.get(idx[0])).centerCrop().into(iv);
                    handler.postDelayed(loop[0], 1100);
                };
                handler.postDelayed(loop[0], 1100);
            }
        }
        dialog.setOnDismissListener(d -> {
            if (loop[0] != null) handler.removeCallbacks(loop[0]);
        });

        btnVideo.setOnClickListener(v -> {
            String url = (ex.youtubeVideoId != null && !ex.youtubeVideoId.isEmpty())
                    ? "https://www.youtube.com/watch?v=" + ex.youtubeVideoId
                    : "https://www.youtube.com/results?search_query=" + Uri.encode(ex.nameEn + " exercise proper form");
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        });

        btnStart.setOnClickListener(v -> {
            dialog.dismiss();
            Intent i = new Intent(requireContext(), ActiveWorkoutActivity.class);
            i.putExtra(ActiveWorkoutActivity.EXTRA_EXERCISE_ID, ex._id);
            i.putExtra(ActiveWorkoutActivity.EXTRA_EXERCISE_NAME, ex.nameAr);
            startActivity(i);
        });

        btnAdd.setOnClickListener(v -> {
            dialog.dismiss();
            showAddToPlaylistDialog(ex);
        });

        dialog.show();
    }
}
