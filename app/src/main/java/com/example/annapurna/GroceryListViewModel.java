// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GroceryListViewModel extends AndroidViewModel {

    private final GroceryDao groceryDao;
    private final PantryDao pantryDao;
    private final ExecutorService executor;
    private LiveData<List<GroceryItemEntity>> allGroceryItems;
    private LiveData<List<PantryItemEntity>> allPantryItems;
    private kotlinx.coroutines.flow.StateFlow<List<GroceryItemEntity>> groceryStateFlow;
    private kotlinx.coroutines.flow.StateFlow<List<PantryItemEntity>> pantryStateFlow;

    public GroceryListViewModel(@NonNull Application application) {
        super(application);
        AppDatabase database = AppDatabase.getInstance(application);
        groceryDao = database.groceryDao();
        pantryDao = database.pantryDao();
        executor = Executors.newSingleThreadExecutor();
    }

    public synchronized LiveData<List<GroceryItemEntity>> getAllGroceryItems() {
        if (allGroceryItems == null) {
            allGroceryItems = groceryDao.getAllGroceryItems();
        }
        return allGroceryItems;
    }

    /** Cached bridge: the same StateFlow instance on every call. */
    public synchronized kotlinx.coroutines.flow.StateFlow<List<GroceryItemEntity>> getGroceryStateFlow() {
        if (groceryStateFlow == null) {
            groceryStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    getAllGroceryItems(), this, java.util.Collections.emptyList());
        }
        return groceryStateFlow;
    }

    public synchronized LiveData<List<PantryItemEntity>> getAllPantryItems() {
        if (allPantryItems == null) {
            allPantryItems = pantryDao.getAllPantryItems();
        }
        return allPantryItems;
    }

    /** Cached bridge: the same StateFlow instance on every call. */
    public synchronized kotlinx.coroutines.flow.StateFlow<List<PantryItemEntity>> getPantryStateFlow() {
        if (pantryStateFlow == null) {
            pantryStateFlow = ViewModelCoroutinesExtensionsKt.toStateFlow(
                    getAllPantryItems(), this, java.util.Collections.emptyList());
        }
        return pantryStateFlow;
    }

    public void insertGroceryItem(String name, String source) {
        executor.execute(() -> new GroceryRepository(groceryDao).addOrMerge(name, source));
    }

    public void togglePurchased(GroceryItemEntity item) {
        executor.execute(() -> {
            item.setPurchased(!item.isPurchased());
            groceryDao.updateGroceryItem(item);
        });
    }

    public void deleteGroceryItem(GroceryItemEntity item) {
        executor.execute(() -> groceryDao.deleteGroceryItem(item));
    }

    public void clearPurchasedItems() {
        executor.execute(groceryDao::deletePurchasedItems);
    }

    public void clearAllGroceryItems() {
        executor.execute(groceryDao::deleteAllGroceryItems);
    }

    @Override
    protected void onCleared() {
        executor.shutdown();
    }
}
