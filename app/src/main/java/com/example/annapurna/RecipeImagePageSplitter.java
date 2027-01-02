// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides where a long recipe picture is cut into pages. It works only with
 * the heights of already measured text lines, and always cuts between two
 * lines, so no line is ever sliced in half. No Android types, so it is unit
 * testable on the JVM.
 */
final class RecipeImagePageSplitter {

    /** One measured line of text. */
    static class Row {
        final int height;
        /** Empty space above the line. Not used when the line is the first on a page. */
        final int gapAbove;
        /** True when the next line must be on the same page, for example after a heading. */
        final boolean keepWithNext;

        Row(int height, int gapAbove, boolean keepWithNext) {
            this.height = height;
            this.gapAbove = gapAbove;
            this.keepWithNext = keepWithNext;
        }
    }

    private RecipeImagePageSplitter() {
    }

    /** Returns the index of the first row of every page, in order. */
    static List<Integer> pageStarts(List<? extends Row> rows, int pageHeight) {
        List<Integer> starts = new ArrayList<>();
        int start = 0;
        while (start < rows.size()) {
            starts.add(start);

            // Fill the page. The first row always goes in, so the loop moves on even if it is too tall.
            int next = start + 1;
            int used = rows.get(start).height;
            while (next < rows.size()
                    && used + rows.get(next).gapAbove + rows.get(next).height <= pageHeight) {
                used += rows.get(next).gapAbove + rows.get(next).height;
                next++;
            }
            if (next == rows.size()) break;

            // Move the cut up while the row above it has to stay with the row below it.
            int cut = next;
            while (cut > start && rows.get(cut - 1).keepWithNext) cut--;
            // A group taller than a whole page cannot stay together, so it is cut where the page is full.
            start = cut > start ? cut : next;
        }
        return starts;
    }
}
