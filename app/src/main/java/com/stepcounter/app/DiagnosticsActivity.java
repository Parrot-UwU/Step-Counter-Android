package com.stepcounter.app;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

public class DiagnosticsActivity extends AppCompatActivity {

    private TextView summaryText;
    private LinearLayout resultsContainer;
    private Button runBtn;
    
    private SensorManager sensorManager;
    private StepRepository repository;
    private int passedCount = 0;
    private int totalCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_diagnostics);

        repository = new StepRepository(this);
        summaryText = findViewById(R.id.summaryText);
        resultsContainer = findViewById(R.id.resultsContainer);
        runBtn = findViewById(R.id.runBtn);
        
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);

        runBtn.setOnClickListener(v -> runAllChecks());
    }

    private void runAllChecks() {
        resultsContainer.removeAllViews();
        passedCount = 0;
        totalCount = 0;
        runBtn.setEnabled(false);
        summaryText.setText("Running checks...");

        // 1. ACTIVITY_RECOGNITION permission
        checkPermission();

        // 2. Step counter sensor present
        checkSensorPresent(Sensor.TYPE_STEP_COUNTER, "Step Counter Sensor");

        // 3. Step detector sensor present
        checkSensorPresent(Sensor.TYPE_STEP_DETECTOR, "Step Detector Sensor");

        // 4. Stored data readable
        checkStorage();

        // 5. Sensor actively registered (Tracking status)
        checkTrackingStatus();

        // 6. Receiving live events (This one is async)
        checkLiveEvents();
    }

    private void checkPermission() {
        boolean granted = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
        }
        
        addResult("Permission: Activity Recognition", granted, granted ? "Granted" : "Permission denied", v -> {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            Uri uri = Uri.fromParts("package", getPackageName(), null);
            intent.setData(uri);
            startActivity(intent);
        });
    }

    private void checkSensorPresent(int sensorType, String name) {
        Sensor sensor = sensorManager.getDefaultSensor(sensorType);
        boolean present = sensor != null;
        addResult(name + " Present", present, present ? "Found hardware" : "Hardware missing on this device", null);
    }

    private void checkStorage() {
        try {
            SharedPreferences prefs = getSharedPreferences("diag_test_prefs", MODE_PRIVATE);
            long testVal = System.currentTimeMillis();
            prefs.edit().putLong("diag_test", testVal).apply();
            long readBack = prefs.getLong("diag_test", -1);
            boolean success = (readBack == testVal);
            addResult("Storage: SharedPreferences", success, success ? "Read/Write successful" : "Failed to read back data", null);
        } catch (Exception e) {
            addResult("Storage: SharedPreferences", false, e.getMessage(), null);
        }
    }

    private void checkTrackingStatus() {
        boolean isTracking = repository.isTracking();
        addResult("Tracking: Active", isTracking, isTracking ? "Sensor listener should be active" : "Tracking is currently toggled OFF", null);
    }

    private void checkLiveEvents() {
        final View itemView = addResult("Live Event Test", false, "Waiting for movement...", null);
        final TextView statusTxt = itemView.findViewById(R.id.checkStatus);
        final TextView reasonTxt = itemView.findViewById(R.id.checkReason);
        
        statusTxt.setText("TESTING...");
        statusTxt.setTextColor(Color.parseColor("#D97706")); // Warning/Amber
        reasonTxt.setVisibility(View.VISIBLE);
        reasonTxt.setText("Shake your phone or take a few steps now (5s window)...");

        final Sensor counter = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        final Sensor detector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
        
        final boolean[] eventReceived = {false};
        
        SensorEventListener listener = new SensorEventListener() {
            @Override
            public void onSensorChanged(SensorEvent event) {
                eventReceived[0] = true;
            }
            @Override
            public void onAccuracyChanged(Sensor sensor, int accuracy) {}
        };

        if (counter != null) sensorManager.registerListener(listener, counter, SensorManager.SENSOR_DELAY_FASTEST);
        if (detector != null) sensorManager.registerListener(listener, detector, SensorManager.SENSOR_DELAY_FASTEST);

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            sensorManager.unregisterListener(listener);
            boolean success = eventReceived[0];
            updateResult(itemView, success, success ? "Received events!" : "No events received during test window");
            finalizeSummary();
            runBtn.setEnabled(true);
        }, 5000);
    }

    private View addResult(String title, boolean success, String reason, View.OnClickListener fixAction) {
        totalCount++;
        if (success) passedCount++;

        View view = LayoutInflater.from(this).inflate(R.layout.item_diagnostic_check, resultsContainer, false);
        ((TextView) view.findViewById(R.id.checkTitle)).setText(title);
        updateResult(view, success, reason);

        Button fixBtn = view.findViewById(R.id.fixBtn);
        if (!success && fixAction != null) {
            fixBtn.setVisibility(View.VISIBLE);
            fixBtn.setOnClickListener(fixAction);
        } else {
            fixBtn.setVisibility(View.GONE);
        }

        resultsContainer.addView(view);
        finalizeSummary();
        return view;
    }

    private void updateResult(View view, boolean success, String reason) {
        TextView statusTxt = view.findViewById(R.id.checkStatus);
        TextView reasonTxt = view.findViewById(R.id.checkReason);

        if (success) {
            statusTxt.setText("PASS");
            statusTxt.setTextColor(Color.parseColor("#16A34A")); // Success green
            reasonTxt.setVisibility(View.GONE);
        } else {
            statusTxt.setText("FAIL");
            statusTxt.setTextColor(Color.parseColor("#DC2626")); // Danger red
            reasonTxt.setVisibility(View.VISIBLE);
            reasonTxt.setText(reason);
        }
    }

    private void finalizeSummary() {
        summaryText.setText(passedCount + "/" + totalCount + " checks passed");
    }
}
