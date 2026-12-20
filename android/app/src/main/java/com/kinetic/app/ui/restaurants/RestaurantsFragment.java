package com.kinetic.app.ui.restaurants;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.DateUtils;
import com.kinetic.app.data.local.entity.FoodLogEntity;
import com.kinetic.app.data.local.entity.PlaylistEntity;
import com.kinetic.app.data.local.entity.PlaylistItemEntity;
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

public class RestaurantsFragment extends Fragment {
    private static final String[] QUICK_CITIES = {"المعادي", "مدينة نصر", "الشيخ زايد", "التجمع الخامس", "سموحة", "وسط البلد"};

    private static final class SpotRow {
        String name, area, order, mapsUrl;
        int calories;
        double protein;
        boolean savedLocal;
    }

    private final List<SpotRow> spots = new ArrayList<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;
    private String dietFilter = "HIGH_PROTEIN";
    private EditText etCity;
    private TextView tvStatus;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_dining, container, false);
        etCity = root.findViewById(R.id.et_city_area);
        tvStatus = root.findViewById(R.id.tv_spots_status);
        View btnSearch = root.findViewById(R.id.btn_search_spots);
        ChipGroup cityChips = root.findViewById(R.id.chip_group_cities);
        ChipGroup filterChips = root.findViewById(R.id.chip_group_dining_filter);
        RecyclerView rv = root.findViewById(R.id.rv_spots);

        for (String city : QUICK_CITIES) {
            Chip c = new Chip(requireContext());
            c.setText(city);
            c.setChipBackgroundColorResource(R.color.kinetic_surface_alt);
            c.setTextColor(requireContext().getColor(R.color.kinetic_ink_secondary));
            c.setChipStrokeWidth(1f);
            c.setChipStrokeColorResource(R.color.kinetic_hairline);
            c.setOnClickListener(v -> {
                etCity.setText(city);
                searchSpots(city);
            });
            cityChips.addView(c);
        }

        filterChips.setOnCheckedStateChangeListener((g, ids) -> {
            if (ids.isEmpty()) return;
            int id = ids.get(0);
            if (id == R.id.chip_df_lowcal) dietFilter = "LOW_CAL";
            else if (id == R.id.chip_df_budget) dietFilter = "BUDGET";
            else if (id == R.id.chip_df_keto) dietFilter = "KETO";
            else dietFilter = "HIGH_PROTEIN";
        });

        rv.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_restaurant_card, parent, false);
                return new RecyclerView.ViewHolder(v) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                SpotRow s = spots.get(position);
                ((TextView) holder.itemView.findViewById(R.id.tv_rest_name)).setText(s.name);
                ((TextView) holder.itemView.findViewById(R.id.tv_rest_area)).setText(
                        (s.area != null && !s.area.isEmpty()) ? s.area : "محفوظ");
                ((TextView) holder.itemView.findViewById(R.id.tv_rest_order)).setText(
                        (s.order != null && !s.order.isEmpty()) ? s.order : "وجبة صحية مقترحة");
                ((TextView) holder.itemView.findViewById(R.id.tv_rest_cal)).setText(s.calories + " سعرة");
                ((TextView) holder.itemView.findViewById(R.id.tv_rest_prot)).setText(Math.round(s.protein) + " جم بروتين");

                View btnSave = holder.itemView.findViewById(R.id.btn_rest_save_pl);
                View btnLog = holder.itemView.findViewById(R.id.btn_rest_log_meal);
                View btnMaps = holder.itemView.findViewById(R.id.btn_rest_maps);

                TactileTouchListener.attach(btnSave);
                TactileTouchListener.attach(btnLog);
                TactileTouchListener.attach(btnMaps);

                btnSave.setOnClickListener(v -> {
                    KineticMotion.hapticTick(v);
                    saveToRestaurantPlaylist(s);
                });
                btnLog.setOnClickListener(v -> {
                    KineticMotion.hapticTick(v);
                    logSpotMealToToday(s);
                });
                btnMaps.setOnClickListener(v -> {
                    String url = (s.mapsUrl != null && s.mapsUrl.startsWith("https://"))
                            ? s.mapsUrl
                            : "https://www.google.com/maps/search/?api=1&query=" + Uri.encode(s.name + " " + s.area);
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                });
            }

            @Override
            public int getItemCount() {
                return spots.size();
            }
        };
        rv.setAdapter(adapter);

        TactileTouchListener.attach(btnSearch);
        btnSearch.setOnClickListener(v -> {
            String city = etCity.getText().toString().trim();
            if (city.isEmpty()) {
                Toast.makeText(getContext(), "اكتب المنطقة أو اختار منطقة من الأعلى", Toast.LENGTH_SHORT).show();
                return;
            }
            KineticMotion.hapticTick(v);
            searchSpots(city);
        });

        loadSavedLocalSpots();
        return root;
    }

    private void loadSavedLocalSpots() {
        AppDatabase.IO.execute(() -> {
            List<PlaylistItemEntity> saved = AppDatabase.getInstance(requireContext())
                    .kineticDao().getItemsByType("RESTAURANT");
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!saved.isEmpty() && spots.isEmpty()) {
                    for (PlaylistItemEntity it : saved) {
                        SpotRow r = new SpotRow();
                        r.name = it.title;
                        r.area = "محفوظ في قائمتك";
                        r.order = it.subtitle;
                        r.calories = it.estimatedCalories;
                        r.protein = it.estimatedProteinG;
                        r.mapsUrl = it.mapsUrl;
                        r.savedLocal = true;
                        spots.add(r);
                    }
                    adapter.notifyDataSetChanged();
                    tvStatus.setText("مطاعمك المحفوظة (" + spots.size() + ") — أو اختار منطقة للبحث عن خيارات جديدة:");
                } else if (spots.isEmpty()) {
                    tvStatus.setText("اختار منطقتك أو اكتبها للبحث عن مطاعم صحية ووجبات محسوبة السعرات.");
                }
            });
        });
    }

    private void searchSpots(String city) {
        tvStatus.setText("جاري البحث عن أفضل المطاعم الصحية في " + city + "...");
        JsonObject body = new JsonObject();
        body.addProperty("cityOrArea", city);
        body.addProperty("dietFilter", dietFilter);
        body.addProperty("lang", "ar");

        ApiClient.getService(requireContext()).discoverRestaurants(body).enqueue(new Callback<JsonObject>() {
            @Override
            public void onResponse(Call<JsonObject> call, Response<JsonObject> res) {
                if (!isAdded()) return;
                if (res.isSuccessful() && res.body() != null && res.body().has("restaurants")) {
                    spots.clear();
                    JsonArray arr = res.body().getAsJsonArray("restaurants");
                    for (int i = 0; i < arr.size(); i++) {
                        JsonObject o = arr.get(i).getAsJsonObject();
                        SpotRow r = new SpotRow();
                        r.name = o.has("name") ? o.get("name").getAsString() : "";
                        r.area = o.has("area") && !o.get("area").isJsonNull() ? o.get("area").getAsString() : city;
                        r.order = o.has("recommendedOrder") ? o.get("recommendedOrder").getAsString() : "";
                        r.calories = o.has("estimatedCalories") ? o.get("estimatedCalories").getAsInt() : 450;
                        r.protein = o.has("estimatedProteinG") ? o.get("estimatedProteinG").getAsDouble() : 35;
                        r.mapsUrl = o.has("mapsUrl") && !o.get("mapsUrl").isJsonNull() ? o.get("mapsUrl").getAsString() : "";
                        spots.add(r);
                    }
                    adapter.notifyDataSetChanged();
                    tvStatus.setText("✓ " + spots.size() + " مطاعم صحية في " + city + " — احفظ أي مطعم أو سجّل وجبته مباشرة:");
                } else {
                    tvStatus.setText("تعذر البحث الآن — جرب منطقة أخرى أو أعد المحاولة.");
                }
            }

            @Override
            public void onFailure(Call<JsonObject> call, Throwable t) {
                if (!isAdded()) return;
                tvStatus.setText("تحقق من الاتصال بالإنترنت.");
            }
        });
    }

    private void saveToRestaurantPlaylist(SpotRow s) {
        AppDatabase.IO.execute(() -> {
            List<PlaylistEntity> existing = AppDatabase.getInstance(requireContext())
                    .kineticDao().getPlaylistsByType("RESTAURANT");
            String plId;
            if (existing.isEmpty()) {
                PlaylistEntity p = new PlaylistEntity();
                p.id = UUID.randomUUID().toString();
                p.type = "RESTAURANT";
                p.title = "مطاعمي الصحية";
                p.description = "قائمة المطاعم الصحية المفضلة";
                p.source = "MANUAL";
                p.updatedAt = System.currentTimeMillis();
                AppDatabase.getInstance(requireContext()).kineticDao().upsertPlaylist(p);
                plId = p.id;
            } else {
                plId = existing.get(0).id;
            }

            PlaylistItemEntity item = new PlaylistItemEntity();
            item.id = UUID.randomUUID().toString();
            item.playlistId = plId;
            item.itemType = "RESTAURANT";
            item.title = s.name;
            item.subtitle = s.order;
            item.mapsUrl = s.mapsUrl;
            item.estimatedCalories = s.calories;
            item.estimatedProteinG = s.protein;
            item.updatedAt = System.currentTimeMillis();
            AppDatabase.getInstance(requireContext()).kineticDao().upsertPlaylistItem(item);

            if (isAdded()) {
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(getContext(), "تم حفظ " + s.name + " في قائمة مطاعمي الصحية ✓", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void logSpotMealToToday(SpotRow s) {
        FoodLogEntity log = new FoodLogEntity();
        log.id = UUID.randomUUID().toString();
        log.logDate = DateUtils.today();
        log.mealSlot = "LUNCH";
        log.foodName = s.name + " — " + s.order;
        log.calories = Math.max(150, s.calories);
        log.proteinG = s.protein;
        log.carbsG = 40;
        log.fatG = 14;
        log.updatedAt = System.currentTimeMillis();
        AppDatabase.IO.execute(() -> {
            AppDatabase.getInstance(requireContext()).kineticDao().upsertFoodLog(log);
            WidgetRefresher.refreshAll(requireContext());
            if (isAdded()) {
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(getContext(), "تم تسجيل وجبة " + s.name + " في سجل اليوم ✓", Toast.LENGTH_SHORT).show());
            }
        });
    }
}
