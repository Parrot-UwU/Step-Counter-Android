package com.stepcounter.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import androidx.activity.result.ActivityResultLauncher;
import androidx.health.connect.client.PermissionController;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final int PERMISSION_REQUEST_CODE = 200;

    private WebView webView;
    private WebAppInterface bridge;
    private SharedPreferences legacyPrefs;
    public StepRepository repository;
    private StepCounterService service;
    private HealthConnectManager healthConnectManager;
    private boolean isBound = false;

    private final ActivityResultLauncher<Set<String>> requestPermissionLauncher =
            registerForActivityResult(PermissionController.createRequestPermissionResultContract(), granted -> {
                notifyState();
            });

    private android.content.ServiceConnection connection = new android.content.ServiceConnection() {
        @Override
        public void onServiceConnected(android.content.ComponentName className, android.os.IBinder serviceBinder) {
            StepCounterService.LocalBinder binder = (StepCounterService.LocalBinder) serviceBinder;
            service = binder.getService();
            isBound = true;
            notifyState();
        }

        @Override
        public void onServiceDisconnected(android.content.ComponentName arg0) {
            isBound = false;
        }
    };

    private boolean sensorAvailable = true;
    private long sessionStartSteps = 0;
    private long sessionStartTime = 0;

    private final android.content.BroadcastReceiver stateReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            notifyState();
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        repository = new StepRepository(this);
        healthConnectManager = new HealthConnectManager(this);
        
        // Migrate legacy data if needed
        legacyPrefs = getSharedPreferences("step_counter_prefs", Context.MODE_PRIVATE);
        if (legacyPrefs.contains("saved_total") && repository.getAllTimeTotal() == 0) {
            repository.addSteps(legacyPrefs.getLong("saved_total", 0));
            legacyPrefs.edit().clear().apply();
        }

        SensorManager sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        sensorAvailable = sensorManager != null && sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;

        webView = new WebView(this);
        WebSettings webSettings = webView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setAllowFileAccess(true);
        webSettings.setAllowContentAccess(true);
        webView.setLayerType(WebView.LAYER_TYPE_HARDWARE, null);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new android.webkit.WebChromeClient());

        bridge = new WebAppInterface(this);
        webView.addJavascriptInterface(bridge, "AndroidNative");

        webView.loadUrl("file:///android_asset/index.html");

        FrameLayout rootLayout = new FrameLayout(this);
        rootLayout.addView(webView);
        setContentView(rootLayout);

        if (repository.isFirstRun()) {
            // Auto-start simulation on first install for testing
            repository.setDebugMode(true);
            repository.setTracking(true);
            startTracking(); // This will request permissions and start service
            
            // Launch health permissions request
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this::requestHealthPermissions, 3000);
            
            // Give it a moment to bind and then start simulation
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                Intent intent = new Intent(this, StepCounterService.class);
                intent.setAction("START_SIMULATION");
                startService(intent);
                notifyState();
            }, 5000);
        } else if (repository.isTracking()) {
            startTrackingService();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        Intent intent = new Intent(this, StepCounterService.class);
        bindService(intent, connection, Context.BIND_AUTO_CREATE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(stateReceiver, new android.content.IntentFilter("com.stepcounter.app.STATE_UPDATE"), Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(stateReceiver, new android.content.IntentFilter("com.stepcounter.app.STATE_UPDATE"));
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (isBound) {
            unbindService(connection);
            isBound = false;
        }
        unregisterReceiver(stateReceiver);
    }

    void startTracking() {
        if (!sensorAvailable) {
            runOnUiThread(() -> Toast.makeText(this, "No step sensor found", Toast.LENGTH_LONG).show());
            notifyState();
            return;
        }

        String[] permissions;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            permissions = new String[]{
                Manifest.permission.ACTIVITY_RECOGNITION, 
                Manifest.permission.POST_NOTIFICATIONS,
                Manifest.permission.FOREGROUND_SERVICE_HEALTH
            };
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions = new String[]{Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS};
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions = new String[]{Manifest.permission.ACTIVITY_RECOGNITION};
        } else {
            permissions = new String[0];
        }

        if (permissions.length > 0) {
            boolean allGranted = true;
            for (String p : permissions) {
                if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (!allGranted) {
                ActivityCompat.requestPermissions(this, permissions, PERMISSION_REQUEST_CODE);
                return;
            }
        }

        sessionStartSteps = repository.getAllTimeTotal();
        sessionStartTime = System.currentTimeMillis();
        repository.setTracking(true);
        startTrackingService();
        notifyState();
    }

    private void startTrackingService() {
        Intent intent = new Intent(this, StepCounterService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    void stopTracking() {
        repository.setTracking(false);
        stopService(new Intent(this, StepCounterService.class));
        
        long steps = repository.getAllTimeTotal() - sessionStartSteps;
        long duration = System.currentTimeMillis() - sessionStartTime;
        if (steps > 0 || duration > 5000) {
            repository.logSession(sessionStartTime, System.currentTimeMillis(), steps);
        }
        
        notifyState();
    }

    void resetCount() {
        repository.resetAll();
        notifyState();
    }

    boolean isSensorAvailable() {
        return sensorAvailable;
    }

    void showDiagnostics() {
        Intent intent = new Intent(this, DiagnosticsActivity.class);
        startActivity(intent);
    }

    public boolean isSimulating() {
        return isBound && service != null && service.isSimulating();
    }

    private boolean hasHealthPermissions = false;

    public boolean hasHealthPermissions() {
        return hasHealthPermissions;
    }

    private void checkHealthPermissions() {
        healthConnectManager.hasAllPermissions(hasAll -> {
            hasHealthPermissions = hasAll;
            notifyState();
        });
    }

    public void requestHealthPermissions() {
        if (healthConnectManager.isAvailable()) {
            requestPermissionLauncher.launch(HealthConnectManager.getPermissions());
        } else {
            Toast.makeText(this, "Health Connect is not installed", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        checkHealthPermissions();
        notifyState();
    }

    public void notifyState() {
        if (webView == null) return;
        runOnUiThread(() -> webView.evaluateJavascript("if(window.onNativeStateUpdate) onNativeStateUpdate();", null));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            boolean allGranted = true;
            for (int res : grantResults) {
                if (res != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (allGranted) {
                startTracking();
            } else {
                Toast.makeText(this, "Permissions required for tracking", Toast.LENGTH_LONG).show();
            }
        }
    }
}

