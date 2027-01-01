// SPDX-License-Identifier: MIT
package com.example.annapurna;

import android.app.Application;
import android.os.Looper;
import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = AnnapurnaApp.class, sdk = 35)
public class GroceryCategoryFilterTest {

    private AppDatabase db;

    @Before
    public void setUp() throws InterruptedException {
        db = AppDatabase.getInstance(RuntimeEnvironment.getApplication());
        runOffMainThread(db::clearAllTables);
    }

    @After
    public void tearDown() throws InterruptedException {
        runOffMainThread(db::clearAllTables);
    }

    @Test
    public void filterByCategory_keepsOnlyMatchingItemsInOrder() {
        List<GroceryItemEntity> items = Arrays.asList(
                item("Milk"), item("Onions"), null, item("Paneer"), item("Eggs"));

        assertEquals(Arrays.asList("Milk", "Paneer"),
                names(GroceryGroupingHelper.filterByCategory(items, "Dairy")));
        assertEquals(Arrays.asList("Eggs"),
                names(GroceryGroupingHelper.filterByCategory(items, "General")));
        assertTrue(GroceryGroupingHelper.filterByCategory(items, "Spices").isEmpty());
    }

    @Test
    public void filterByCategory_nullCategoryKeepsEverythingAndNullListIsEmpty() {
        assertEquals(Arrays.asList("Milk", "Onions"), names(GroceryGroupingHelper.filterByCategory(
                Arrays.asList(item("Milk"), item("Onions")), null)));
        assertTrue(GroceryGroupingHelper.filterByCategory(null, null).isEmpty());
    }

    @Test
    public void chipsFilterTheListAndAllRestoresIt() throws InterruptedException {
        runOffMainThread(() -> {
            db.groceryDao().insertGroceryItem(item("Milk"));
            db.groceryDao().insertGroceryItem(item("Onions"));
        });

        try (ActivityController<GroceryListActivity> controller =
                     Robolectric.buildActivity(GroceryListActivity.class)) {
            GroceryListActivity activity = controller.setup().get();
            awaitItemCount(activity, 2);

            activity.findViewById(R.id.chipFilterDairy).performClick();
            awaitItemCount(activity, 1);

            activity.findViewById(R.id.chipFilterSpices).performClick();
            awaitItemCount(activity, 0);
            assertEquals(View.VISIBLE,
                    activity.findViewById(R.id.tvGroceryFilterEmpty).getVisibility());
            assertEquals(View.GONE, activity.findViewById(R.id.layoutGroceryEmpty).getVisibility());

            activity.findViewById(R.id.chipFilterAll).performClick();
            awaitItemCount(activity, 2);
            assertEquals(View.GONE,
                    activity.findViewById(R.id.tvGroceryFilterEmpty).getVisibility());
        }
    }

    @Test
    public void selectedChipStillFiltersAfterRecreation() throws InterruptedException {
        runOffMainThread(() -> {
            db.groceryDao().insertGroceryItem(item("Milk"));
            db.groceryDao().insertGroceryItem(item("Onions"));
        });

        try (ActivityController<GroceryListActivity> controller =
                     Robolectric.buildActivity(GroceryListActivity.class)) {
            awaitItemCount(controller.setup().get(), 2);
            controller.get().findViewById(R.id.chipFilterDairy).performClick();

            controller.recreate();

            awaitItemCount(controller.get(), 1);
        }
    }

    private static GroceryItemEntity item(String name) {
        return new GroceryItemEntity(name, "Manual");
    }

    private static List<String> names(List<GroceryItemEntity> items) {
        List<String> names = new ArrayList<>();
        for (GroceryItemEntity item : items) {
            names.add(item.getName());
        }
        return names;
    }

    private static void awaitItemCount(GroceryListActivity activity, int count)
            throws InterruptedException {
        RecyclerView list = activity.findViewById(R.id.rvGroceryList);
        awaitCondition(() -> list.getAdapter().getItemCount() == count,
                "Expected " + count + " visible grocery items");
    }

    private static void runOffMainThread(Runnable work) throws InterruptedException {
        Thread thread = new Thread(work);
        thread.start();
        thread.join(5000);
    }

    private static void awaitCondition(BooleanSupplier condition, String failureMessage)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(25);
        }
        assertTrue(failureMessage, condition.getAsBoolean());
    }
}
