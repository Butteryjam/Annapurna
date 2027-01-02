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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Dao
public interface RecipeLabelDao {
    @Query("SELECT * FROM recipe_labels ORDER BY name COLLATE NOCASE ASC")
    LiveData<List<RecipeLabelEntity>> getAllLabels();

    @Query("SELECT * FROM recipe_labels ORDER BY name COLLATE NOCASE ASC")
    List<RecipeLabelEntity> getAllLabelsList();

    @Query("SELECT * FROM recipe_labels WHERE name = :name COLLATE NOCASE LIMIT 1")
    RecipeLabelEntity getLabelByName(String name);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertLabel(RecipeLabelEntity label);

    @Update
    void updateLabel(RecipeLabelEntity label);

    @Delete
    void deleteLabel(RecipeLabelEntity label);

    @Query("DELETE FROM recipe_labels WHERE id = :labelId")
    void deleteLabelById(int labelId);

    @Query("SELECT * FROM recipe_label_cross_ref")
    LiveData<List<RecipeLabelCrossRef>> getAllCrossRefs();

    @Query("SELECT * FROM recipe_label_cross_ref")
    List<RecipeLabelCrossRef> getAllCrossRefsList();

    @Query("SELECT l.* FROM recipe_labels l INNER JOIN recipe_label_cross_ref c ON c.labelId = l.id WHERE c.recipeId = :recipeId ORDER BY l.name COLLATE NOCASE ASC")
    LiveData<List<RecipeLabelEntity>> getLabelsForRecipe(int recipeId);

    @Query("SELECT l.* FROM recipe_labels l INNER JOIN recipe_label_cross_ref c ON c.labelId = l.id WHERE c.recipeId = :recipeId ORDER BY l.name COLLATE NOCASE ASC")
    List<RecipeLabelEntity> getLabelsForRecipeList(int recipeId);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long[] insertCrossRefs(List<RecipeLabelCrossRef> crossRefs);

    default int ensureLabelId(String name) {
        RecipeLabelEntity existing = getLabelByName(name);
        if (existing != null) return existing.getId();
        long id = insertLabel(new RecipeLabelEntity(name));
        if (id > 0) return (int) id;
        RecipeLabelEntity raced = getLabelByName(name);
        return raced != null ? raced.getId() : -1;
    }

    /** Resolve the collection and add only missing memberships in one transaction. */
    @Transaction
    default int addToCollection(Set<Integer> recipeIds, int labelId, String newName) {
        if (recipeIds.isEmpty()) throw new IllegalArgumentException("No recipes selected");
        if (labelId <= 0) {
            String name = RecipeLabelUtil.normalizeName(newName);
            if (name.isEmpty() || name.contains(",")) {
                throw new IllegalArgumentException("Invalid collection name");
            }
            labelId = ensureLabelId(name);
            if (labelId <= 0) throw new IllegalStateException("Missing collection");
        }
        List<RecipeLabelCrossRef> refs = new ArrayList<>(recipeIds.size());
        for (int id : recipeIds) refs.add(new RecipeLabelCrossRef(id, labelId));

        // Room returns -1 for each ignored (already present) membership.
        int added = 0;
        for (long rowId : insertCrossRefs(refs)) {
            if (rowId != -1L) added++;
        }
        return added;
    }

    @Query("SELECT * FROM recipe_label_cross_ref WHERE recipeId = :recipeId")
    List<RecipeLabelCrossRef> getCrossRefsForRecipe(int recipeId);

    // A label removed while Undo was available must not be recreated.
    @Query("INSERT OR IGNORE INTO recipe_label_cross_ref (recipeId, labelId) " +
            "SELECT :recipeId, id FROM recipe_labels WHERE id = :labelId")
    void restoreCrossRefIfLabelExists(int recipeId, int labelId);

    @Query("DELETE FROM recipe_label_cross_ref WHERE recipeId = :recipeId")
    void deleteCrossRefsForRecipe(int recipeId);

    @Query("INSERT OR IGNORE INTO recipe_label_cross_ref (recipeId, labelId) " +
            "SELECT :toRecipeId, labelId FROM recipe_label_cross_ref WHERE recipeId = :fromRecipeId")
    void copyCrossRefs(int fromRecipeId, int toRecipeId);

    @Query("UPDATE OR IGNORE recipe_label_cross_ref SET labelId = :newLabelId WHERE labelId = :oldLabelId")
    void moveCrossRefs(int oldLabelId, int newLabelId);
}
