// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

public class AppFunctionDispatcherTest {

    @Test
    public void groceryWriteIsQueuedAndUsesTrimmedItem() {
        ArrayDeque<Runnable> pending = new ArrayDeque<>();
        List<String> inserted = new ArrayList<>();
        AppFunctionDispatcher dispatcher = new AppFunctionDispatcher(
                pending::add,
                inserted::add,
                query -> {
                    throw new AssertionError("Search should not launch");
                });

        assertTrue(dispatcher.dispatch(
                AppFunctionDispatcher.FUNCTION_ADD_GROCERY_STAPLE, "  Turmeric  "));
        assertTrue(inserted.isEmpty());
        assertEquals(1, pending.size());

        pending.remove().run();

        assertEquals(1, inserted.size());
        assertEquals("Turmeric", inserted.get(0));
    }

    @Test
    public void groceryWriteRejectsBlankAndExcessivelyLongNames() {
        ArrayDeque<Runnable> pending = new ArrayDeque<>();
        AppFunctionDispatcher dispatcher = new AppFunctionDispatcher(
                pending::add,
                item -> {
                    throw new AssertionError("Invalid grocery item should not be inserted");
                },
                query -> {
                    throw new AssertionError("Search should not launch");
                });

        assertFalse(dispatcher.dispatch(
                AppFunctionDispatcher.FUNCTION_ADD_GROCERY_STAPLE, "   "));
        assertFalse(dispatcher.dispatch(
                AppFunctionDispatcher.FUNCTION_ADD_GROCERY_STAPLE,
                "x".repeat(AppFunctionDispatcher.MAX_GROCERY_NAME_LENGTH + 1)));
        assertTrue(pending.isEmpty());
    }

    @Test
    public void searchLaunchesWithTrimmedQuery() {
        List<String> launchedQueries = new ArrayList<>();
        AppFunctionDispatcher dispatcher = new AppFunctionDispatcher(
                Runnable::run,
                item -> {
                    throw new AssertionError("Grocery write should not run");
                },
                launchedQueries::add);

        assertTrue(dispatcher.dispatch(
                AppFunctionDispatcher.FUNCTION_SEARCH_RECIPE_VAULT, "  masala dosa  "));
        assertEquals(1, launchedQueries.size());
        assertEquals("masala dosa", launchedQueries.get(0));
    }

    @Test
    public void searchQueryIsBounded() {
        String query = "q".repeat(AppFunctionDispatcher.MAX_SEARCH_QUERY_LENGTH + 20);

        assertEquals(AppFunctionDispatcher.MAX_SEARCH_QUERY_LENGTH,
                AppFunctionDispatcher.normalizeSearchQuery(query).length());
    }

    @Test
    public void unknownFunctionAndRejectedWriteReturnFalse() {
        AppFunctionDispatcher dispatcher = new AppFunctionDispatcher(
                command -> {
                    throw new RejectedExecutionException("closed");
                },
                item -> {
                },
                query -> {
                });

        assertFalse(dispatcher.dispatch("unknown", "value"));
        assertFalse(dispatcher.dispatch(
                AppFunctionDispatcher.FUNCTION_ADD_GROCERY_STAPLE, "Rice"));
    }

    @Test
    public void nullSearchQueryBecomesEmptyQuery() {
        assertEquals("", AppFunctionDispatcher.normalizeSearchQuery(null));
    }
}
