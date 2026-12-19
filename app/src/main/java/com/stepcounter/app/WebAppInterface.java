package com.stepcounter.app;

import android.content.Intent;
import android.webkit.JavascriptInterface;

public class WebAppInterface {
    private final MainActivity activity;

    WebAppInterface(MainActivity activity) {
        this.activity = activity;
    }

    @JavascriptInterface
    public void startTracking() {
        activity.startTracking();
    }

    @JavascriptInterface
    public void stopTracking() {
        activity.stopTracking();
    }

    @JavascriptInterface
    public void resetCount() {
        activity.resetCount();
    }

    @JavascriptInterface
    public long getTodayCount() {
        return activity.repository.getTodayCount();
    }

    @JavascriptInterface
    public long getAllTimeTotal() {
        return activity.repository.getAllTimeTotal();
    }

    @JavascriptInterface
    public boolean isTracking() {
        return activity.repository.isTracking();
    }

    @JavascriptInterface
    public boolean isSensorAvailable() {
        return activity.isSensorAvailable();
    }

    @JavascriptInterface
    public void showDiagnostics() {
        activity.showDiagnostics();
    }

    @JavascriptInterface
    public void adjustSteps(long delta) {
        activity.repository.adjustSteps(delta);
        activity.notifyState();
    }

    @JavascriptInterface
    public float getStrideLength() {
        return activity.repository.getStrideLength();
    }

    @JavascriptInterface
    public void setStrideLength(float length) {
        activity.repository.setStrideLength(length);
        activity.notifyState();
    }

    @JavascriptInterface
    public String getAccentColor() {
        return activity.repository.getAccentColor();
    }

    @JavascriptInterface
    public void setAccentColor(String color) {
        activity.repository.setAccentColor(color);
        activity.notifyState();
    }

    @JavascriptInterface
    public boolean isDebugMode() {
        return activity.repository.isDebugMode();
    }

    @JavascriptInterface
    public void setDebugMode(boolean enabled) {
        activity.repository.setDebugMode(enabled);
        activity.notifyState();
    }

    @JavascriptInterface
    public boolean isSimulating() {
        return activity.isSimulating();
    }

    @JavascriptInterface
    public void startSimulation() {
        Intent intent = new Intent(activity, StepCounterService.class);
        intent.setAction("START_SIMULATION");
        activity.startService(intent);
        activity.notifyState();
    }

    @JavascriptInterface
    public void stopSimulation() {
        Intent intent = new Intent(activity, StepCounterService.class);
        intent.setAction("STOP_SIMULATION");
        activity.startService(intent);
        activity.notifyState();
    }

    @JavascriptInterface
    public void simulateSteps(long count) {
        activity.repository.addSteps(count);
        activity.notifyState();
    }

    @JavascriptInterface
    public String getHistoryJson() {
        return activity.repository.getHistoryJson();
    }

    @JavascriptInterface
    public String getSessionsJson() {
        return activity.repository.getSessionsJson();
    }

    @JavascriptInterface
    public String getMilestones() {
        return activity.repository.getMilestones();
    }

    @JavascriptInterface
    public void setMilestones(String milestones) {
        activity.repository.setMilestones(milestones);
        activity.notifyState();
    }

    @JavascriptInterface
    public boolean hasHealthPermissions() {
        return activity.hasHealthPermissions();
    }

    @JavascriptInterface
    public void requestHealthPermissions() {
        activity.requestHealthPermissions();
    }
}
