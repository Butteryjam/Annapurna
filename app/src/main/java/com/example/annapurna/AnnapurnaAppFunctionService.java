// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;

import androidx.annotation.Nullable;

/**
 * Entry point service exposing Annapurna kitchen workflows (search recipes, add grocery items,
 * start cooking session) for system voice assistants and shortcuts.
 */
public class AnnapurnaAppFunctionService extends Service {

    public static final String ACTION_EXECUTE_APP_FUNCTION = "com.example.annapurna.action.EXECUTE_APP_FUNCTION";
    public static final String EXTRA_FUNCTION_NAME = "com.example.annapurna.extra.FUNCTION_NAME";
    public static final String EXTRA_FUNCTION_ARG = "com.example.annapurna.extra.FUNCTION_ARG";

    private final IBinder binder = new LocalBinder();

    public class LocalBinder extends Binder {
        public AnnapurnaAppFunctionService getService() {
            return AnnapurnaAppFunctionService.this;
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_EXECUTE_APP_FUNCTION.equals(intent.getAction())) {
            String functionName = intent.getStringExtra(EXTRA_FUNCTION_NAME);
            String functionArg = intent.getStringExtra(EXTRA_FUNCTION_ARG);
            handleAppFunction(functionName, functionArg);
        }
        return START_NOT_STICKY;
    }

    public boolean handleAppFunction(String functionName, String functionArg) {
        AnnapurnaApp app = (AnnapurnaApp) getApplication();
        AppFunctionDispatcher dispatcher = new AppFunctionDispatcher(
                app.getDiskIOExecutor(),
                item -> new GroceryRepository(
                        AppDatabase.getInstance(getApplicationContext()))
                        .addOrMerge(item, "Voice Assistant"),
                query -> {
                    Intent searchIntent = new Intent(this, MainActivity.class);
                    searchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    searchIntent.putExtra(MainActivity.EXTRA_SEARCH_QUERY, query);
                    startActivity(searchIntent);
                });
        return dispatcher.dispatch(functionName, functionArg);
    }
}
