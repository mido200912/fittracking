package com.kinetic.app.ui.coach;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.kinetic.app.R;

public class CoachActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_coach);
        if (savedInstanceState == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.coach_activity_container, new CoachFragment())
                    .commit();
        }
    }
}
