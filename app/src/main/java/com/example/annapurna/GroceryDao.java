// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Update;

import java.util.List;

@Dao
public interface GroceryDao {

    @Query("SELECT * FROM grocery_items ORDER BY isPurchased ASC, id DESC")
    LiveData<List<GroceryItemEntity>> getAllGroceryItems();

    @Query("SELECT * FROM grocery_items ORDER BY isPurchased ASC, id DESC")
    List<GroceryItemEntity> getAllGroceryItemsList();

    @Query("SELECT * FROM grocery_items WHERE isPurchased = 1 ORDER BY id DESC")
    List<GroceryItemEntity> getPurchasedItems();

    @Query("SELECT * FROM grocery_items WHERE isPurchased = 0 ORDER BY id DESC")
    List<GroceryItemEntity> getUnpurchasedItems();

    @Query("SELECT name FROM grocery_items WHERE isPurchased = 0 AND name IS NOT NULL")
    List<String> getUnpurchasedNames();

    @Query("SELECT name FROM grocery_items WHERE name IS NOT NULL")
    List<String> getNames();

    // Keep Java's Unicode equalsIgnoreCase and trim semantics; SQLite NOCASE is ASCII-only.
    default boolean hasUnpurchasedName(String name) {
        if (name == null) return false;
        for (String existing : getUnpurchasedNames()) {
            if (existing.trim().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertGroceryItem(GroceryItemEntity item);

    /**
     * Inserts only when no unpurchased item already carries this name. The
     * check and the insert share one transaction, so rapid repeated adds
     * cannot both pass the check. Returns true when a row was inserted.
     */
    @Transaction
    default boolean insertGroceryItemIfAbsent(GroceryItemEntity item) {
        if (item == null || hasUnpurchasedName(item.getName())) return false;
        insertGroceryItem(item);
        return true;
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertGroceryItems(List<GroceryItemEntity> items);

    @Update
    void updateGroceryItem(GroceryItemEntity item);

    @Query("UPDATE grocery_items SET isPurchased = :isPurchased WHERE id = :id")
    void updatePurchasedStatus(int id, boolean isPurchased);

    @Delete
    void deleteGroceryItem(GroceryItemEntity item);

    @Query("DELETE FROM grocery_items WHERE isPurchased = 1")
    void deletePurchasedItems();

    @Query("DELETE FROM grocery_items")
    void deleteAllGroceryItems();
}
