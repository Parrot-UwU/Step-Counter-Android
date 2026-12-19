package com.stepcounter.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class StepRepository {
    private static final String PREFS_NAME = "step_counter_prefs_v2";
    private static final String KEY_ALL_TIME_TOTAL = "all_time_total";
    private static final String KEY_TODAY_COUNT = "today_count";
    private static final String KEY_LAST_DATE = "last_date";
    private static final String KEY_HISTORY = "history_json";
    private static final String KEY_SESSIONS = "sessions_json";
    private static final String KEY_BASELINE_RAW = "baseline_raw";
    private static final String KEY_TRACKING = "is_tracking";
    private static final String KEY_STRIDE_LENGTH = "stride_length";
    private static final String KEY_ACCENT_COLOR = "accent_color";
    private static final String KEY_DEBUG_MODE = "debug_mode";
    private static final String KEY_MILESTONES = "milestones";
    private static final String KEY_FIRST_RUN = "first_run_v2";

    private final SharedPreferences prefs;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());

    public StepRepository(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        checkDayRollover();
    }

    public synchronized void checkDayRollover() {
        String today = dateFormat.format(new Date());
        String lastDate = prefs.getString(KEY_LAST_DATE, "");

        if (!today.equals(lastDate)) {
            if (!lastDate.isEmpty()) {
                saveToHistory(lastDate, prefs.getLong(KEY_TODAY_COUNT, 0), isDebugMode());
            }
            prefs.edit()
                    .putString(KEY_LAST_DATE, today)
                    .putLong(KEY_TODAY_COUNT, 0)
                    .putBoolean(KEY_DEBUG_MODE, false)
                    .apply();
        }
    }

    public synchronized void addSteps(long steps) {
        checkDayRollover();
        long allTime = getAllTimeTotal() + steps;
        long today = getTodayCount() + steps;
        
        prefs.edit()
                .putLong(KEY_ALL_TIME_TOTAL, allTime)
                .putLong(KEY_TODAY_COUNT, today)
                .apply();
    }

    public synchronized void adjustSteps(long delta) {
        checkDayRollover();
        long allTime = Math.max(0, getAllTimeTotal() + delta);
        long today = Math.max(0, getTodayCount() + delta);
        
        prefs.edit()
                .putLong(KEY_ALL_TIME_TOTAL, allTime)
                .putLong(KEY_TODAY_COUNT, today)
                .apply();
    }

    public long getAllTimeTotal() {
        return prefs.getLong(KEY_ALL_TIME_TOTAL, 0);
    }

    public long getTodayCount() {
        return prefs.getLong(KEY_TODAY_COUNT, 0);
    }

    public void setBaselineRaw(float baseline) {
        prefs.edit().putFloat(KEY_BASELINE_RAW, baseline).apply();
    }

    public float getBaselineRaw() {
        return prefs.getFloat(KEY_BASELINE_RAW, -1f);
    }

    public void setTracking(boolean tracking) {
        prefs.edit().putBoolean(KEY_TRACKING, tracking).apply();
    }

    public boolean isTracking() {
        return prefs.getBoolean(KEY_TRACKING, false);
    }

    public float getStrideLength() {
        return prefs.getFloat(KEY_STRIDE_LENGTH, 0.75f);
    }

    public void setStrideLength(float length) {
        prefs.edit().putFloat(KEY_STRIDE_LENGTH, length).apply();
    }

    public String getAccentColor() {
        return prefs.getString(KEY_ACCENT_COLOR, "#4F46E5");
    }

    public void setAccentColor(String color) {
        prefs.edit().putString(KEY_ACCENT_COLOR, color).apply();
    }

    public boolean isDebugMode() {
        return prefs.getBoolean(KEY_DEBUG_MODE, false);
    }

    public void setDebugMode(boolean enabled) {
        prefs.edit().putBoolean(KEY_DEBUG_MODE, enabled).apply();
    }

    public String getSessionsJson() {
        return prefs.getString(KEY_SESSIONS, "[]");
    }

    public synchronized void logSession(long start, long end, long steps) {
        try {
            JSONArray sessions = new JSONArray(getSessionsJson());
            JSONObject entry = new JSONObject();
            entry.put("start", start);
            entry.put("end", end);
            entry.put("steps", steps);
            
            JSONArray newSessions = new JSONArray();
            newSessions.put(entry);
            for (int i = 0; i < Math.min(sessions.length(), 49); i++) {
                newSessions.put(sessions.get(i));
            }
            prefs.edit().putString(KEY_SESSIONS, newSessions.toString()).apply();
        } catch (JSONException e) {
            Log.e("StepRepository", "Error logging session", e);
        }
    }

    public String getHistoryJson() {
        return prefs.getString(KEY_HISTORY, "[]");
    }

    private void saveToHistory(String date, long count, boolean wasDebug) {
        try {
            JSONArray history = new JSONArray(getHistoryJson());
            JSONObject entry = new JSONObject();
            entry.put("date", date);
            entry.put("count", count);
            entry.put("debug", wasDebug);
            
            JSONArray newHistory = new JSONArray();
            newHistory.put(entry);
            for (int i = 0; i < history.length(); i++) {
                newHistory.put(history.get(i));
            }
            
            prefs.edit().putString(KEY_HISTORY, newHistory.toString()).apply();
        } catch (JSONException e) {
            Log.e("StepRepository", "Error saving history", e);
        }
    }

    public void resetAll() {
        prefs.edit()
                .putLong(KEY_ALL_TIME_TOTAL, 0)
                .putLong(KEY_TODAY_COUNT, 0)
                .putFloat(KEY_BASELINE_RAW, -1f)
                .putBoolean(KEY_DEBUG_MODE, false)
                .apply();
    }

    public boolean isFirstRun() {
        boolean first = prefs.getBoolean(KEY_FIRST_RUN, true);
        if (first) {
            prefs.edit().putBoolean(KEY_FIRST_RUN, false).apply();
        }
        return first;
    }

    public String getMilestones() {
        return prefs.getString(KEY_MILESTONES, "1000,5000,10000");
    }

    public void setMilestones(String milestones) {
        prefs.edit().putString(KEY_MILESTONES, milestones).apply();
    }
}
