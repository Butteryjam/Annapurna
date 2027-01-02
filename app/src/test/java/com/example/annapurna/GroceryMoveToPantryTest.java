// SPDX-License-Identifier: MIT
package com.example.annapurna;

import android.app.Application;

import androidx.room.Room;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class GroceryMoveToPantryTest {

    private AppDatabase db;

    @Before
    public void setUp() {
        db = Room.inMemoryDatabaseBuilder(
                        RuntimeEnvironment.getApplication(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        db.pantryDao().insertPantryItem(new PantryItemEntity("Rice", "2 kg", 1_800_000_000_000L));
        db.groceryDao().insertGroceryItems(Arrays.asList(
                grocery("rice", true), grocery("Milk", true), grocery("Apples", false)));
    }

    @After
    public void tearDown() {
        db.close();
    }

    private static GroceryItemEntity grocery(String name, boolean purchased) {
        GroceryItemEntity item = new GroceryItemEntity(name, "Manual");
        item.setPurchased(purchased);
        return item;
    }

    private List<String> groceryNames() {
        List<String> names = new ArrayList<>();
        for (GroceryItemEntity item : db.groceryDao().getAllGroceryItemsList()) names.add(item.getName());
        Collections.sort(names);
        return names;
    }

    private List<String> pantryNames() {
        List<String> names = new ArrayList<>();
        for (PantryItemEntity item : db.pantryDao().getAllPantryItemsList()) names.add(item.getName());
        Collections.sort(names);
        return names;
    }

    @Test
    public void clearAndAdd_insertsOnlyTheItemThePantryLacks() {
        GroceryListActivity.ClearedPurchases cleared = GroceryListActivity.clearPurchased(db, true);

        assertEquals(2, cleared.groceryItems.size());
        assertEquals(1, cleared.pantryItems.size());
        assertEquals(Collections.singletonList("Apples"), groceryNames());
        assertEquals(Arrays.asList("Milk", "Rice"), pantryNames());
        for (PantryItemEntity item : db.pantryDao().getAllPantryItemsList()) {
            if ("Rice".equals(item.getName())) {
                assertEquals("2 kg", item.getQuantity());
                assertEquals(Long.valueOf(1_800_000_000_000L), item.getExpiryDateMillis());
            } else {
                assertEquals(GroceryGroupingHelper.PANTRY_IN_STOCK, item.getQuantity());
                assertTrue(item.isAvailable());
            }
        }
    }

    @Test
    public void undo_restoresGroceriesAndRemovesOnlyTheAddedPantryItem() {
        GroceryListActivity.undoClearPurchased(db, GroceryListActivity.clearPurchased(db, true));

        assertEquals(Arrays.asList("Apples", "Milk", "rice"), groceryNames());
        assertEquals(2, GroceryGroupingHelper.countPurchased(db.groceryDao().getAllGroceryItemsList()));
        assertEquals(Collections.singletonList("Rice"), pantryNames());
    }

    @Test
    public void clearOnly_leavesThePantryUntouched() {
        GroceryListActivity.ClearedPurchases cleared = GroceryListActivity.clearPurchased(db, false);

        assertTrue(cleared.pantryItems.isEmpty());
        assertEquals(Collections.singletonList("Apples"), groceryNames());
        assertEquals(Collections.singletonList("Rice"), pantryNames());
    }

    @Test
    public void clearAndAdd_whenEverythingPurchasedIsAlreadyInPantry_addsNothing() {
        db.pantryDao().insertPantryItem(new PantryItemEntity("Milk", "1 L", null));

        GroceryListActivity.ClearedPurchases cleared = GroceryListActivity.clearPurchased(db, true);

        assertEquals(2, cleared.groceryItems.size());
        assertTrue(cleared.pantryItems.isEmpty());
        assertEquals(Collections.singletonList("Apples"), groceryNames());
        assertEquals(Arrays.asList("Milk", "Rice"), pantryNames());
    }

    @Test
    public void clearPurchased_whenNothingIsPurchased_isANoOp() {
        db.groceryDao().deleteAllGroceryItems();
        db.groceryDao().insertGroceryItem(grocery("Apples", false));

        GroceryListActivity.ClearedPurchases cleared = GroceryListActivity.clearPurchased(db, true);

        assertTrue(cleared.groceryItems.isEmpty());
        assertTrue(cleared.pantryItems.isEmpty());
        assertEquals(Collections.singletonList("Apples"), groceryNames());
        assertEquals(Collections.singletonList("Rice"), pantryNames());
    }

    @Test
    public void newPantryItemsFor_skipsBlanksAndRepeats() {
        List<PantryItemEntity> added = GroceryGroupingHelper.newPantryItemsFor(
                Arrays.asList(grocery(" Milk ", true), grocery("milk", true),
                        grocery("  ", true), grocery(null, true), null),
                Collections.emptyList());

        assertEquals(1, added.size());
        assertEquals("Milk", added.get(0).getName());
        assertTrue(GroceryGroupingHelper.newPantryItemsFor(null, null).isEmpty());
    }
}
