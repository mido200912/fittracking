package com.kinetic.app.ui.playlists;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.chip.ChipGroup;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.KineticDao;
import com.kinetic.app.data.local.SeedCatalogLoader;
import com.kinetic.app.data.local.entity.PlaylistEntity;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
import com.kinetic.app.ui.main.MainActivity;
import com.kinetic.app.ui.views.KineticMotion;
import com.kinetic.app.ui.views.TactileTouchListener;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PlaylistsFragment extends Fragment {
    private static final class PlaylistCardModel {
        PlaylistEntity entity;
        int itemCount;
        String coverImageUrl;
    }

    private final List<PlaylistCardModel> allCards = new ArrayList<>();
    private final List<PlaylistCardModel> visibleCards = new ArrayList<>();
    private String activeTypeFilter = "ALL";
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;
    private View emptyView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_playlists, container, false);

        View btnNew = root.findViewById(R.id.btn_new_playlist);
        View btnCoach = root.findViewById(R.id.btn_open_coach);
        View btnImport = root.findViewById(R.id.btn_import_playlist_dialog);
        ChipGroup filterGroup = root.findViewById(R.id.chip_group_playlist_filter);
        emptyView = root.findViewById(R.id.layout_playlists_empty);
        RecyclerView rv = root.findViewById(R.id.rv_playlists);

        TactileTouchListener.attach(btnNew);
        TactileTouchListener.attach(btnCoach);
        TactileTouchListener.attach(btnImport);

        btnCoach.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).switchTab(R.id.nav_coach);
            }
        });
        btnNew.setOnClickListener(v -> showCreateDialog());
        btnImport.setOnClickListener(v -> showImportDialog());

        filterGroup.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_pl_workout) activeTypeFilter = "WORKOUT";
            else if (id == R.id.chip_pl_meal) activeTypeFilter = "MEAL_PLAN";
            else if (id == R.id.chip_pl_restaurant) activeTypeFilter = "RESTAURANT";
            else activeTypeFilter = "ALL";
            applyFilter();
        });

        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_playlist_youtube_card, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                PlaylistCardModel m = visibleCards.get(position);
                PlaylistEntity p = m.entity;

                ImageView ivCover = holder.itemView.findViewById(R.id.iv_pl_cover);
                TextView tvType = holder.itemView.findViewById(R.id.tv_pl_type_badge);
                TextView tvCount = holder.itemView.findViewById(R.id.tv_pl_count_badge);
                TextView tvTitle = holder.itemView.findViewById(R.id.tv_pl_card_title);
                TextView tvDesc = holder.itemView.findViewById(R.id.tv_pl_card_desc);

                tvTitle.setText(p.title);
                String typeLabel;
                String unitLabel;
                if ("MEAL_PLAN".equals(p.type)) {
                    typeLabel = "خطة وجبات";
                    unitLabel = m.itemCount + " وجبات";
                } else if ("RESTAURANT".equals(p.type)) {
                    typeLabel = "مطاعم صحية";
                    unitLabel = m.itemCount + " مطاعم";
                } else {
                    typeLabel = "قائمة تمارين";
                    unitLabel = m.itemCount + " تمارين";
                }
                tvType.setText(typeLabel);
                tvCount.setText(unitLabel);
                tvDesc.setText((p.description != null && !p.description.isEmpty())
                        ? p.description : "اضغط للتشغيل أو التعديل أو المشاركة");

                if (m.coverImageUrl != null && !m.coverImageUrl.isEmpty()) {
                    Glide.with(holder.itemView.getContext()).load(m.coverImageUrl).centerCrop().into(ivCover);
                } else {
                    ivCover.setImageDrawable(null);
                    ivCover.setBackgroundResource(
                            "MEAL_PLAN".equals(p.type) ? R.drawable.bg_hero_card : R.drawable.bg_accent_banner);
                }

                TactileTouchListener.attach(holder.itemView);
                holder.itemView.setOnClickListener(v -> {
                    KineticMotion.hapticTick(v);
                    Intent i = new Intent(requireContext(), PlaylistDetailActivity.class);
                    i.putExtra(PlaylistDetailActivity.EXTRA_PLAYLIST_ID, p.id);
                    i.putExtra(PlaylistDetailActivity.EXTRA_TITLE, p.title);
                    startActivity(i);
                });

                holder.itemView.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(requireContext())
                            .setTitle("حذف القائمة")
                            .setMessage("هل تريد حذف قائمة \"" + p.title + "\"؟")
                            .setPositiveButton("حذف", (d, w) -> AppDatabase.IO.execute(() -> {
                                KineticDao dao = AppDatabase.getInstance(requireContext()).kineticDao();
                                dao.deleteItemsForPlaylist(p.id);
                                dao.deletePlaylist(p.id);
                                loadPlaylists();
                            }))
                            .setNegativeButton("إلغاء", null)
                            .show();
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return visibleCards.size();
            }
        };
        rv.setAdapter(adapter);
        return root;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadPlaylists();
    }

    private void loadPlaylists() {
        AppDatabase.IO.execute(() -> {
            KineticDao dao = AppDatabase.getInstance(requireContext()).kineticDao();
            List<PlaylistEntity> loaded = dao.getAllPlaylists();
            List<PlaylistCardModel> built = new ArrayList<>();
            for (PlaylistEntity p : loaded) {
                PlaylistCardModel m = new PlaylistCardModel();
                m.entity = p;
                List<PlaylistItemEntity> items = dao.getItemsForPlaylist(p.id);
                m.itemCount = items.size();
                for (PlaylistItemEntity it : items) {
                    if (it.imageUrl != null && !it.imageUrl.isEmpty()) {
                        m.coverImageUrl = it.imageUrl;
                        break;
                    }
                    if (it.exerciseId != null && !it.exerciseId.isEmpty()) {
                        SeedCatalogLoader.ExerciseEntry ex = SeedCatalogLoader.findExerciseById(requireContext(), it.exerciseId);
                        if (ex != null && ex.imageUrls != null && !ex.imageUrls.isEmpty()) {
                            m.coverImageUrl = ex.imageUrls.get(0);
                            break;
                        }
                    }
                }
                built.add(m);
            }
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                allCards.clear();
                allCards.addAll(built);
                applyFilter();
            });
        });
    }

    private void applyFilter() {
        visibleCards.clear();
        for (PlaylistCardModel m : allCards) {
            if ("ALL".equals(activeTypeFilter) || activeTypeFilter.equals(m.entity.type)) {
                visibleCards.add(m);
            }
        }
        if (emptyView != null) {
            emptyView.setVisibility(visibleCards.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void showCreateDialog() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 28, 48, 12);

        EditText input = new EditText(requireContext());
        input.setHint("مثال: يوم صدر وتراي أو وجبات تنشيف");

        RadioGroup rg = new RadioGroup(requireContext());
        rg.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton rbW = new RadioButton(requireContext());
        rbW.setText("تمارين");
        rbW.setId(View.generateViewId());
        rbW.setChecked(true);
        RadioButton rbM = new RadioButton(requireContext());
        rbM.setText("وجبات");
        rbM.setId(View.generateViewId());
        RadioButton rbR = new RadioButton(requireContext());
        rbR.setText("مطاعم");
        rbR.setId(View.generateViewId());
        rg.addView(rbW);
        rg.addView(rbM);
        rg.addView(rbR);

        box.addView(input);
        box.addView(rg);

        new AlertDialog.Builder(requireContext())
                .setTitle("إنشاء قائمة تشغيل جديدة")
                .setView(box)
                .setPositiveButton("إنشاء", (d, w) -> {
                    String title = input.getText().toString().trim();
                    if (title.isEmpty()) return;
                    String type = rbM.isChecked() ? "MEAL_PLAN" : (rbR.isChecked() ? "RESTAURANT" : "WORKOUT");
                    PlaylistEntity p = new PlaylistEntity();
                    p.id = UUID.randomUUID().toString();
                    p.type = type;
                    p.title = title;
                    p.description = "قائمة مخصصة";
                    p.source = "MANUAL";
                    p.updatedAt = System.currentTimeMillis();
                    AppDatabase.IO.execute(() -> {
                        AppDatabase.getInstance(requireContext()).kineticDao().upsertPlaylist(p);
                        loadPlaylists();
                    });
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void showImportDialog() {
        EditText input = new EditText(requireContext());
        input.setHint("اكتب كود القائمة: FT-XXXXXX");
        input.setPadding(48, 32, 48, 24);
        new AlertDialog.Builder(requireContext())
                .setTitle("استيراد قائمة بكود مشاركة")
                .setView(input)
                .setPositiveButton("استيراد", (d, w) -> {
                    String code = input.getText().toString().trim().toUpperCase();
                    if (code.isEmpty()) {
                        Toast.makeText(getContext(), "اكتب الكود الأول", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Intent i = new Intent(requireContext(), PlaylistDetailActivity.class);
                    i.putExtra(PlaylistDetailActivity.EXTRA_IMPORT_CODE, code);
                    startActivity(i);
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }
}
