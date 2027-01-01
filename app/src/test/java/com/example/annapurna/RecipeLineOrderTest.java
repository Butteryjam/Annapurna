package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class RecipeLineOrderTest {
    @Test public void movesRowsAndKeepsEveryLineTextTogether() {
        List<String> lines = RecipeLineOrder.parse("2 cups rice\n1 tsp salt\nMix well");
        assertTrue(RecipeLineOrder.move(lines, 0, 1));
        assertEquals("1 tsp salt\n2 cups rice\nMix well", RecipeLineOrder.serialize(lines));
    }

    @Test public void preservesBlankLinesAndSectionHeadingsAsIndependentRows() {
        String source = "For the sauce:\n\n2 tbsp oil\nFor garnish:\nCoriander";
        List<String> lines = RecipeLineOrder.parse(source);
        assertEquals(Arrays.asList("For the sauce:", "", "2 tbsp oil", "For garnish:", "Coriander"), lines);
        assertTrue(RecipeLineOrder.move(lines, 2, 3));
        assertEquals("For the sauce:\n\nFor garnish:\n2 tbsp oil\nCoriander", RecipeLineOrder.serialize(lines));
    }

    @Test public void keepsTrailingBlankLinesAndHandlesEmptyInput() {
        assertEquals(Arrays.asList("One", ""), RecipeLineOrder.parse("One\n"));
        assertEquals("One\n", RecipeLineOrder.serialize(RecipeLineOrder.parse("One\n")));
        assertTrue(RecipeLineOrder.parse("").isEmpty());
        assertTrue(RecipeLineOrder.parse(null).isEmpty());
    }

    @Test public void rejectsInvalidMovesWithoutChangingLines() {
        List<String> lines = RecipeLineOrder.parse("First\nSecond");
        assertFalse(RecipeLineOrder.move(lines, -1, 1));
        assertFalse(RecipeLineOrder.move(lines, 0, 2));
        assertEquals("First\nSecond", RecipeLineOrder.serialize(lines));
    }
}
