package com.stepcounter.app;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.health.connect.client.HealthConnectClient;
import androidx.health.connect.client.permission.HealthPermission;
import androidx.health.connect.client.records.StepsRecord;
import androidx.health.connect.client.records.metadata.Metadata;

import kotlin.coroutines.Continuation;
import kotlin.coroutines.CoroutineContext;
import kotlin.coroutines.EmptyCoroutineContext;
import kotlin.jvm.JvmClassMappingKt;
import kotlin.reflect.KClass;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class HealthConnectManager {
    private final Context context;
    private HealthConnectClient healthConnectClient;

    public HealthConnectManager(Context context) {
        this.context = context.getApplicationContext();
        initializeClient();
    }

    private void initializeClient() {
        try {
            if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                this.healthConnectClient = HealthConnectClient.getOrCreate(context);
            } else {
                this.healthConnectClient = null;
            }
        } catch (Exception e) {
            Log.e("HealthConnect", "Initialization failed", e);
            this.healthConnectClient = null;
        }
    }

    public boolean isAvailable() {
        if (healthConnectClient == null) initializeClient();
        return healthConnectClient != null;
    }

    public void writeSteps(long count, Instant start, Instant end) {
        if (!isAvailable()) return;

        StepsRecord record = new StepsRecord(
                start,
                ZoneOffset.UTC,
                end,
                ZoneOffset.UTC,
                count,
                new Metadata()
        );

        Continuation<Object> continuation = new Continuation<Object>() {
            @NonNull
            @Override
            public CoroutineContext getContext() {
                return EmptyCoroutineContext.INSTANCE;
            }

            @Override
            public void resumeWith(@NonNull Object result) {
                if (result instanceof Throwable) {
                    Log.e("HealthConnect", "Error writing steps", (Throwable) result);
                } else {
                    Log.d("HealthConnect", "Successfully wrote " + count + " steps");
                }
            }
        };

        try {
            healthConnectClient.insertRecords(Collections.singletonList(record), continuation);
        } catch (Exception e) {
            Log.e("HealthConnect", "Exception during insertRecords", e);
            healthConnectClient = null; // Reset to try re-init later
        }
    }
    
    public static Set<String> getPermissions() {
        return new HashSet<>(Arrays.asList(
                HealthPermission.getReadPermission(JvmClassMappingKt.getKotlinClass(StepsRecord.class)),
                HealthPermission.getWritePermission(JvmClassMappingKt.getKotlinClass(StepsRecord.class))
        ));
    }

    public void hasAllPermissions(OnPermissionCheckListener listener) {
        if (!isAvailable()) {
            listener.onResult(false);
            return;
        }

        Set<String> requiredPermissions = getPermissions();
        Continuation<Set<String>> continuation = new Continuation<Set<String>>() {
            @NonNull
            @Override
            public CoroutineContext getContext() {
                return EmptyCoroutineContext.INSTANCE;
            }

            @Override
            public void resumeWith(@NonNull Object result) {
                if (result instanceof Set) {
                    Set<String> granted = (Set<String>) result;
                    listener.onResult(granted.containsAll(requiredPermissions));
                } else {
                    listener.onResult(false);
                }
            }
        };

        healthConnectClient.getPermissionController().getGrantedPermissions(continuation);
    }

    public interface OnPermissionCheckListener {
        void onResult(boolean hasAll);
    }
}
