package com.example.annapurna;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Utilities for preserving and moving newline-delimited recipe rows. */
final class RecipeLineOrder {
    private RecipeLineOrder() {}

    static List<String> parse(String text) {
        if (text == null || text.isEmpty()) return new ArrayList<>();
        return new ArrayList<>(Arrays.asList(text.split("\\R", -1)));
    }

    static boolean move(List<String> lines, int from, int to) {
        if (from < 0 || to < 0 || from >= lines.size() || to >= lines.size() || from == to) return false;
        Collections.swap(lines, from, to);
        return true;
    }

    static String serialize(List<String> lines) {
        return String.join("\n", lines);
    }
}
