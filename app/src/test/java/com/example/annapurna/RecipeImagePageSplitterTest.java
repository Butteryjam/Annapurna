// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class RecipeImagePageSplitterTest {

    private static final int PAGE = 100;

    private static RecipeImagePageSplitter.Row row(int height, int gapAbove, boolean keepWithNext) {
        return new RecipeImagePageSplitter.Row(height, gapAbove, keepWithNext);
    }

    private static RecipeImagePageSplitter.Row line(int height) {
        return row(height, 0, false);
    }

    private static List<Integer> split(RecipeImagePageSplitter.Row... rows) {
        return RecipeImagePageSplitter.pageStarts(Arrays.asList(rows), PAGE);
    }

    @Test
    public void nothingToDrawGivesNoPages() {
        assertEquals(Collections.emptyList(), split());
    }

    @Test
    public void textThatExactlyFillsThePageStaysOnOnePage() {
        assertEquals(Collections.singletonList(0), split(line(40), row(40, 20, false)));
    }

    @Test
    public void onePixelTooMuchStartsANewPage() {
        assertEquals(Arrays.asList(0, 1), split(line(40), row(40, 21, false)));
    }

    @Test
    public void gapAboveTheFirstLineOfAPageIsNotCounted() {
        // The third line fits on page 2 only because the 50 gap above the second line is dropped.
        assertEquals(Arrays.asList(0, 1), split(line(60), row(60, 50, false), line(40)));
    }

    @Test
    public void headingMovesToTheNextPageWithItsFirstLine() {
        assertEquals(Arrays.asList(0, 1), split(line(60), row(30, 0, true), line(30)));
    }

    @Test
    public void twoHeadingsInARowMoveTogether() {
        assertEquals(Arrays.asList(0, 1),
                split(line(40), row(20, 0, true), row(20, 0, true), line(40)));
    }

    @Test
    public void groupTallerThanAPageIsCutWhereThePageIsFull() {
        assertEquals(Arrays.asList(0, 2),
                split(row(50, 0, true), row(50, 0, true), row(50, 0, true), line(50)));
    }

    @Test
    public void lineTallerThanAPageGetsItsOwnPage() {
        assertEquals(Arrays.asList(0, 1, 2), split(line(10), line(500), line(10)));
    }

    @Test
    public void longListKeepsEveryLineInOrderAndInsideThePage() {
        List<RecipeImagePageSplitter.Row> rows = new ArrayList<>();
        for (int i = 0; i < 500; i++) rows.add(row(7 + i % 5, i % 3, i % 11 == 0));
        List<Integer> starts = RecipeImagePageSplitter.pageStarts(rows, PAGE);

        assertEquals(0, (int) starts.get(0));
        for (int page = 0; page < starts.size(); page++) {
            int end = page + 1 < starts.size() ? starts.get(page + 1) : rows.size();
            int used = 0;
            for (int i = starts.get(page); i < end; i++) {
                used += rows.get(i).height + (i == starts.get(page) ? 0 : rows.get(i).gapAbove);
            }
            assertEquals("page " + page + " has lines and fits", true, used > 0 && used <= PAGE);
            assertEquals("page " + page + " does not end with a heading", false,
                    end < rows.size() && rows.get(end - 1).keepWithNext);
        }
    }
}
