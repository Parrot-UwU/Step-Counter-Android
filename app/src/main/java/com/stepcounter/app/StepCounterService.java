package com.stepcounter.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.pm.ServiceInfo;
import android.appwidget.AppWidgetManager;
import java.time.Instant;
import java.time.ZoneOffset;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import java.util.HashSet;
import java.util.Set;

public class StepCounterService extends Service implements SensorEventListener {
    private static final String CHANNEL_ID = "step_counter_channel";
    private static final String MILESTONE_CHANNEL_ID = "milestone_channel";
    private static final int NOTIFICATION_ID = 1;

    private SensorManager sensorManager;
    private Sensor stepCounterSensor;
    private StepRepository repository;
    private final IBinder binder = new LocalBinder();

    private Set<Integer> reachedMilestones = new HashSet<>();
    private HealthConnectManager healthConnectManager;
    private final android.os.Handler simulationHandler = new android.os.Handler();
    private boolean isSimulating = false;
    private long simStartTime = 0;

    public class LocalBinder extends Binder {
        StepCounterService getService() {
            return StepCounterService.this;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        repository = new StepRepository(this);
        healthConnectManager = new HealthConnectManager(this);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            stepCounterSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        }
        createNotificationChannels();
    }

    public boolean isSimulating() {
        return isSimulating;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "START_SIMULATION".equals(intent.getAction())) {
            startSimulationPattern();
        } else if (intent != null && "STOP_SIMULATION".equals(intent.getAction())) {
            stopSimulationPattern();
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, getNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH);
        } else {
            startForeground(NOTIFICATION_ID, getNotification());
        }
        registerSensor();
        return START_STICKY;
    }

    private void startSimulationPattern() {
        if (isSimulating) return;
        isSimulating = true;
        simStartTime = System.currentTimeMillis();
        runSimulationStep();
    }

    private void stopSimulationPattern() {
        isSimulating = false;
        simulationHandler.removeCallbacksAndMessages(null);
    }

    private void runSimulationStep() {
        if (!isSimulating) return;

        long elapsed = System.currentTimeMillis() - simStartTime;
        long cycleTime = elapsed % 35000; // 30s ON + 5s OFF = 35s cycle

        if (cycleTime < 30000) {
            // During 30s ON period: 2 steps per second
            repository.addSteps(2);
            repository.setDebugMode(true); // Flag that today contains simulated data
            writeToHealthConnect(2);
            checkMilestones(repository.getTodayCount());
            updateNotification();
            updateWidget();
            
            // Trigger next steps in 1 second
            simulationHandler.postDelayed(this::runSimulationStep, 1000);
        } else {
            // During 5s OFF period: wait until the 30s + 5s cycle finishes
            long delay = 35000 - cycleTime;
            simulationHandler.postDelayed(this::runSimulationStep, delay);
        }
        
        // Notify MainActivity via broadcast or local method if bound
        Intent intent = new Intent("com.stepcounter.app.STATE_UPDATE");
        sendBroadcast(intent);
    }

    private void writeToHealthConnect(long steps) {
        if (healthConnectManager != null && healthConnectManager.isAvailable()) {
            java.time.Instant now = java.time.Instant.now();
            healthConnectManager.writeSteps(steps, now.minusSeconds(1), now);
        }
    }

    private void registerSensor() {
        if (sensorManager != null && stepCounterSensor != null) {
            sensorManager.registerListener(this, stepCounterSensor, SensorManager.SENSOR_DELAY_NORMAL);
        }
    }

    private void unregisterSensor() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onDestroy() {
        stopSimulationPattern();
        unregisterSensor();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_STEP_COUNTER) {
            float rawValue = event.values[0];
            float baseline = repository.getBaselineRaw();

            if (baseline < 0 || rawValue < baseline) {
                repository.setBaselineRaw(rawValue);
            } else {
                long newSteps = (long) (rawValue - baseline);
                if (newSteps > 0) {
                    repository.addSteps(newSteps);
                    writeToHealthConnect(newSteps);
                    repository.setBaselineRaw(rawValue);
                    checkMilestones(repository.getTodayCount());
                    updateNotification();
                    updateWidget();
                }
            }
        }
    }

    private void checkMilestones(long todaySteps) {
        String[] milestonesStr = repository.getMilestones().split(",");
        for (String m : milestonesStr) {
            try {
                int milestone = Integer.parseInt(m.trim());
                if (todaySteps >= milestone && !reachedMilestones.contains(milestone)) {
                    sendMilestoneNotification(milestone);
                    reachedMilestones.add(milestone);
                }
            } catch (NumberFormatException ignored) {}
        }
    }

    private void sendMilestoneNotification(int milestone) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        Notification notification = new NotificationCompat.Builder(this, MILESTONE_CHANNEL_ID)
                .setContentTitle("Milestone Reached!")
                .setContentText("Congratulations! You've reached " + milestone + " steps today.")
                .setSmallIcon(R.drawable.icon_512)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build();
        manager.notify(milestone, notification);
    }

    private void updateNotification() {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        manager.notify(NOTIFICATION_ID, getNotification());

        // Push to Health Connect if possible
        long steps = repository.getTodayCount();
        if (steps > 0 && steps % 10 == 0) { // Every 10 steps to avoid spamming HC
            Instant now = Instant.now();
            healthConnectManager.writeSteps(steps, now.minusSeconds(30), now);
        }
    }

    private Notification getNotification() {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Step Counter Active")
                .setContentText("Today's steps: " + repository.getTodayCount())
                .setSmallIcon(R.drawable.icon_512)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setSilent(true)
                .build();
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID, "Step Counter Service", NotificationManager.IMPORTANCE_LOW);
            NotificationChannel milestoneChannel = new NotificationChannel(
                    MILESTONE_CHANNEL_ID, "Milestones", NotificationManager.IMPORTANCE_HIGH);
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(serviceChannel);
                manager.createNotificationChannel(milestoneChannel);
            }
        }
    }

    private void updateWidget() {
        Intent intent = new Intent(this, StepWidget.class);
        intent.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        sendBroadcast(intent);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
