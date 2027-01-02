// Copyright (c) 2026 Shashank Singh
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

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class RecipeCollectionTest {
    private AppDatabase db;
    private RecipeLabelDao labels;
    private int dal;
    private Set<Integer> selected;

    @Before
    public void setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase.class)
                .allowMainThreadQueries().build();
        labels = db.recipeLabelDao();
        dal = (int) db.recipeDao().insertRecipe(new RecipeEntity("Dal", "", "", ""));
        int rice = (int) db.recipeDao().insertRecipe(new RecipeEntity("Rice", "", "", ""));
        selected = new LinkedHashSet<>(Arrays.asList(dal, rice));
    }

    @After
    public void tearDown() {
        db.close();
    }

    @Test
    public void existingCollectionCountsOnlyNewMembershipsAndPreservesOtherLabels() {
        int family = labels.ensureLabelId("Family");
        labels.addToCollection(Collections.singleton(dal), family, null);
        labels.addToCollection(Collections.singleton(dal), 0, "Quick");
        assertEquals(1, labels.addToCollection(selected, family, null));
        assertEquals(0, labels.addToCollection(selected, family, null));
        assertEquals(2, labels.getLabelsForRecipeList(dal).size());
        assertEquals(3, labels.getAllCrossRefsList().size());
    }

    @Test
    public void newCollectionNormalizesAndReusesExistingName() {
        assertEquals(2, labels.addToCollection(selected, 0, "  Weeknight   Dinners "));
        assertEquals(0, labels.addToCollection(selected, 0, "weeknight dinners"));
        assertEquals(1, labels.getAllLabelsList().size());
        assertEquals("Weeknight Dinners", labels.getAllLabelsList().get(0).getName());
        assertEquals(2, labels.getAllCrossRefsList().size());
    }

    @Test
    public void invalidInputDoesNotCreateEmptyCollections() {
        for (String name : Arrays.asList("  ", "Quick, Easy")) {
            assertThrows(IllegalArgumentException.class, () -> labels.addToCollection(selected, 0, name));
        }
        assertThrows(IllegalArgumentException.class,
                () -> labels.addToCollection(Collections.emptySet(), 0, "Empty"));
        assertTrue(labels.getAllLabelsList().isEmpty());
    }

    @Test
    public void missingRecipeRollsBackEntireCollection() {
        selected.add(Integer.MAX_VALUE);
        assertThrows(RuntimeException.class, () -> labels.addToCollection(selected, 0, "Dinner"));
        assertNull(labels.getLabelByName("Dinner"));
        assertTrue(labels.getAllCrossRefsList().isEmpty());
    }
}
