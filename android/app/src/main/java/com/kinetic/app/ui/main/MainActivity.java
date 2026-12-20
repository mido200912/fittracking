package com.kinetic.app.ui.main;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.kinetic.app.R;
import com.kinetic.app.data.local.AppDatabase;
import com.kinetic.app.data.local.SeedCatalogLoader;
import com.kinetic.app.data.local.entity.UserProfileEntity;
import com.kinetic.app.ui.coach.CoachFragment;
import com.kinetic.app.ui.library.ExerciseLibraryFragment;
import com.kinetic.app.ui.onboarding.OnboardingActivity;
import com.kinetic.app.ui.playlists.PlaylistDetailActivity;
import com.kinetic.app.ui.playlists.PlaylistsFragment;
import com.kinetic.app.ui.restaurants.RestaurantsFragment;
import com.kinetic.app.ui.today.TodayFragment;

public class MainActivity extends AppCompatActivity {
    private BottomNavigationView bottomNav;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Preload 898 exercises + 50 Egyptian foods off UI thread so Library & QuickLog open instantly
        AppDatabase.IO.execute(() -> {
            SeedCatalogLoader.loadExercises(this);
            SeedCatalogLoader.loadArabicFoods(this);
        });

        // Request POST_NOTIFICATIONS on Android 13+ so calendar reminders fire cleanly
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }

        if (savedInstanceState == null) {
            AppDatabase.IO.execute(() -> {
                UserProfileEntity profile = AppDatabase.getInstance(this).kineticDao().getProfile();
                if (profile == null || !profile.onboardingDone) {
                    runOnUiThread(() -> startActivity(new Intent(this, OnboardingActivity.class)));
                }
            });
        }

        bottomNav = findViewById(R.id.bottom_nav);
        bottomNav.setOnItemSelectedListener(item -> {
            Fragment next;
            int id = item.getItemId();
            if (id == R.id.nav_playlists) {
                next = new PlaylistsFragment();
            } else if (id == R.id.nav_library) {
                next = new ExerciseLibraryFragment();
            } else if (id == R.id.nav_coach) {
                next = new CoachFragment();
            } else if (id == R.id.nav_spots) {
                next = new RestaurantsFragment();
            } else {
                next = new TodayFragment();
            }
            getSupportFragmentManager()
                    .beginTransaction()
                    .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
                    .replace(R.id.fragment_container, next)
                    .commit();
            return true;
        });

        if (savedInstanceState == null) {
            bottomNav.setSelectedItemId(R.id.nav_today);
        }

        handleDeepLink(getIntent());
    }

    public void switchTab(int menuItemId) {
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(menuItemId);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleDeepLink(intent);
    }

    private void handleDeepLink(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        Uri uri = intent.getData();
        if ("kinetic".equals(uri.getScheme()) && "playlist".equals(uri.getHost())) {
            String code = uri.getLastPathSegment();
            if (code != null && !code.isEmpty()) {
                Intent i = new Intent(this, PlaylistDetailActivity.class);
                i.putExtra(PlaylistDetailActivity.EXTRA_IMPORT_CODE, code);
                startActivity(i);
            }
        }
    }
}
