// SPDX-License-Identifier: MIT
package com.example.annapurna;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class ImportQueueStoreTest {
    private Context context;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences("import_queue", Context.MODE_PRIVATE)
                .edit().clear().commit();
    }

    @Test
    public void enqueueDedupesAndPollsInOrder() {
        assertTrue(ImportQueueStore.enqueue(context, "https://youtu.be/a"));
        assertTrue(ImportQueueStore.enqueue(context, "https://youtu.be/b"));
        assertFalse(ImportQueueStore.enqueue(context, "https://youtu.be/a"));
        assertEquals(2, ImportQueueStore.size(context));
        assertEquals("https://youtu.be/a", ImportQueueStore.poll(context));
        assertEquals("https://youtu.be/b", ImportQueueStore.poll(context));
        assertEquals("", ImportQueueStore.poll(context));
    }

    @After
    public void tearDown() {
        ImportQueueStore.clear(context);
    }

    private ImportQueueStore.QueuedItem only() {
        assertEquals(1, ImportQueueStore.size(context));
        return ImportQueueStore.queuedItems(context).get(0);
    }

    @Test
    public void failedRetryKeepsTheLink() {
        ImportQueueStore.enqueue(context, "https://youtu.be/a");
        assertEquals(ImportQueueStore.State.WAITING, ImportQueueStore.stateOf(only()));

        assertTrue(ImportQueueStore.beginRetry("https://youtu.be/a"));
        assertEquals(ImportQueueStore.State.RETRYING, ImportQueueStore.stateOf(only()));
        ImportQueueStore.failRetry(context, "https://youtu.be/a", "network_error", 0L);

        assertEquals(ImportQueueStore.State.FAILED, ImportQueueStore.stateOf(only()));
        assertEquals("network_error", only().lastFailureReason);
        assertTrue(ImportQueueStore.beginRetry("https://youtu.be/a"));
    }

    @Test
    public void onlyOneAttemptRunsPerLink() {
        assertTrue(ImportQueueStore.beginRetry("https://youtu.be/a"));
        assertFalse(ImportQueueStore.beginRetry("https://youtu.be/a"));
        ImportQueueStore.endRetry("https://youtu.be/a");
        assertTrue(ImportQueueStore.beginRetry("https://youtu.be/a"));
    }

    @Test
    public void removingAfterSuccessReleasesTheLink() {
        ImportQueueStore.enqueue(context, "https://youtu.be/a");
        ImportQueueStore.beginRetry("https://youtu.be/a");
        ImportQueueStore.remove(context, "https://youtu.be/a");

        assertEquals(0, ImportQueueStore.size(context));
        assertTrue(ImportQueueStore.beginRetry("https://youtu.be/a"));
    }

    @Test
    public void enqueueRejectsBlank() {
        assertFalse(ImportQueueStore.enqueue(context, "  "));
        assertFalse(ImportQueueStore.enqueue(context, null));
        assertEquals(0, ImportQueueStore.size(context));
    }
}
