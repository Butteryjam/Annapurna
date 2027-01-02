// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

/** Routes assistant actions while keeping database work off the main thread. */
final class AppFunctionDispatcher {

    private static final String TAG = "AppFunctionService";

    static final String FUNCTION_ADD_GROCERY_STAPLE = "addGroceryStaple";
    static final String FUNCTION_SEARCH_RECIPE_VAULT = "searchRecipeVault";
    static final int MAX_GROCERY_NAME_LENGTH = 120;
    static final int MAX_SEARCH_QUERY_LENGTH = 256;

    interface GroceryWriter {
        void insert(String item);
    }

    interface SearchLauncher {
        void open(String query);
    }

    private final Executor diskExecutor;
    private final GroceryWriter groceryWriter;
    private final SearchLauncher searchLauncher;

    AppFunctionDispatcher(
            Executor diskExecutor,
            GroceryWriter groceryWriter,
            SearchLauncher searchLauncher
    ) {
        this.diskExecutor = diskExecutor;
        this.groceryWriter = groceryWriter;
        this.searchLauncher = searchLauncher;
    }

    boolean dispatch(String functionName, String functionArg) {
        if (FUNCTION_ADD_GROCERY_STAPLE.equals(functionName)) {
            String item = normalizeGroceryName(functionArg);
            if (item.isEmpty()) {
                return false;
            }
            try {
                diskExecutor.execute(() -> {
                    try {
                        groceryWriter.insert(item);
                    } catch (RuntimeException e) {
                        AppLog.warn(TAG, "Failed adding grocery staple", e);
                    }
                });
                return true;
            } catch (RejectedExecutionException e) {
                AppLog.warn(TAG, "Grocery write executor rejected request", e);
                return false;
            }
        }

        if (FUNCTION_SEARCH_RECIPE_VAULT.equals(functionName)) {
            searchLauncher.open(normalizeSearchQuery(functionArg));
            return true;
        }

        if (functionName != null) {
            AppLog.warn(TAG, "Unknown function request: " + functionName);
        }
        return false;
    }

    static String normalizeGroceryName(String raw) {
        if (raw == null) {
            return "";
        }
        String item = raw.trim();
        return item.length() <= MAX_GROCERY_NAME_LENGTH ? item : "";
    }

    static String normalizeSearchQuery(String raw) {
        if (raw == null) {
            return "";
        }
        String query = raw.trim();
        return query.length() <= MAX_SEARCH_QUERY_LENGTH
                ? query
                : query.substring(0, MAX_SEARCH_QUERY_LENGTH);
    }
}
