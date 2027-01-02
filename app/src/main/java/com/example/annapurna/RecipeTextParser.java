// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses copied recipe text without network access or external services. */
public final class RecipeTextParser {

    private static final Pattern LIST_MARKER = Pattern.compile(
            "^\\s*(?:[\\p{N}]+\\s*[.)]\\s*|[\\p{N}]+\\s*:\\s*|[-*+•●▪◦‣–—]+\\s*)");
    private static final Pattern QUANTITY = Pattern.compile(
            "(?iu)^\\s*(?:[\\p{N}]+(?:[./][\\p{N}]+)?|[½⅓⅔¼¾⅛⅜⅝⅞])"
                    + "(?:\\s*[-–]\\s*[\\p{N}]+)?\\s+\\S.*$");
    private static final Pattern BARE_NUMBERED_STEP = Pattern.compile(
            "^\\s*[\\p{N}]+\\s+(?=(?iu)(?:add|mix|stir|heat|cook|boil|fry|bake|chop|combine|serve|"
                    + "डाल|मिल|पका|भून|उबाल|काट|गरम|परोस))");
    private static final Pattern ACTION_VERB = Pattern.compile(
            "(?iu)(?:^|\\b)(?:add|mix|stir|heat|cook|boil|fry|bake|chop|combine|whisk|pour|"
                    + "cover|simmer|drain|grind|knead|serve|preheat|marinate|"
                    + "डालें|डालकर|मिलाएं|मिलाकर|पकाएं|पकाकर|भूनें|उबालें|काटें|गरम करें|परोसें)");

    private static final String[] INGREDIENT_HEADINGS = {
            "ingredients", "ingredient", "ingredient list", "ingredients list",
            "what you need", "what you will need", "what you ll need",
            "सामग्री", "सामग्री सूची", "सामग्री की सूची", "आवश्यक सामग्री",
            "ingredients सामग्री", "सामग्री ingredients"
    };
    private static final String[] INSTRUCTION_HEADINGS = {
            "instructions", "instruction", "directions", "direction", "method",
            "steps", "step", "preparation", "how to make", "how to prepare",
            "विधि", "बनाने की विधि", "बनाने का तरीका", "निर्देश", "तैयारी",
            "instructions विधि", "विधि instructions"
    };
    private static final String[] TITLE_HEADINGS = {
            "recipe", "recipe name", "title", "dish", "dish name"
    };

    private RecipeTextParser() {
    }

    public static ParsedRecipe parse(String rawText) {
        Builder result = new Builder();
        if (rawText == null || rawText.trim().isEmpty()) return result.build();

        Section section = Section.NONE;
        boolean titleHeadingPending = false;
        String[] lines = rawText.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        for (String rawLine : lines) {
            String line = cleanOuterWhitespace(rawLine);
            if (line.isEmpty()) continue;

            HeadingMatch heading = matchHeading(line, INGREDIENT_HEADINGS, Section.INGREDIENTS);
            if (heading == null) {
                heading = matchHeading(line, INSTRUCTION_HEADINGS, Section.INSTRUCTIONS);
            }
            if (heading != null) {
                section = heading.section;
                if (!heading.remainder.isEmpty()) addToSection(result, section, heading.remainder);
                titleHeadingPending = false;
                continue;
            }

            HeadingMatch titleHeading = matchHeading(line, TITLE_HEADINGS, Section.NONE);
            if (titleHeading != null) {
                if (titleHeading.remainder.isEmpty()) {
                    titleHeadingPending = true;
                } else if (result.title.isEmpty()) {
                    result.title = cleanOuterWhitespace(titleHeading.remainder);
                    titleHeadingPending = false;
                } else {
                    result.leftovers.add(line);
                }
                continue;
            }

            if (looksLikeUnknownHeading(line)) {
                result.leftovers.add(line);
                if (section != Section.NONE) section = Section.LEFTOVERS;
                titleHeadingPending = false;
                continue;
            }

            String content = stripListMarker(line);
            boolean listItem = !content.equals(line);
            if (section == Section.LEFTOVERS) {
                result.leftovers.add(line);
                continue;
            }
            if (section == Section.NONE && result.title.isEmpty() && line.trim().startsWith("#")) {
                result.title = cleanMarkdownHeading(line);
                continue;
            }
            if (titleHeadingPending && result.title.isEmpty() && !listItem) {
                result.title = content;
                titleHeadingPending = false;
                continue;
            }
            titleHeadingPending = false;

            if (section != Section.NONE) {
                addToSection(result, section, content);
                continue;
            }

            if (looksLikeQuantity(content)) {
                result.ingredients.add(content);
            } else if (looksLikeInstruction(content)) {
                result.instructions.add(stripBareNumberedStep(content));
            } else if (listItem && hasNumberedMarker(line)) {
                result.instructions.add(content);
            } else if (listItem) {
                result.ingredients.add(content);
            } else if (result.title.isEmpty()) {
                result.title = content;
            } else {
                result.leftovers.add(line);
            }
        }
        return result.build();
    }

    private static void addToSection(Builder result, Section section, String rawLine) {
        String content = stripListMarker(rawLine);
        if (section == Section.INGREDIENTS) {
            result.ingredients.add(content);
        } else if (section == Section.INSTRUCTIONS) {
            result.instructions.add(stripBareNumberedStep(content));
        }
    }

    private static String stripBareNumberedStep(String line) {
        return BARE_NUMBERED_STEP.matcher(line).replaceFirst("").trim();
    }

    private static HeadingMatch matchHeading(String line, String[] aliases, Section section) {
        String candidate = cleanMarkdownHeading(line);
        String header = candidate;
        String remainder = "";

        int colon = candidate.indexOf(':');
        if (colon >= 0) {
            header = candidate.substring(0, colon);
            remainder = candidate.substring(colon + 1).trim();
        } else {
            Matcher dash = Pattern.compile("\\s+[–—-]\\s+").matcher(candidate);
            if (dash.find()) {
                header = candidate.substring(0, dash.start());
                remainder = candidate.substring(dash.end()).trim();
            }
        }

        String normalized = normalizeHeading(header);
        for (String alias : aliases) {
            if (normalized.equals(normalizeHeading(alias))) {
                return new HeadingMatch(section, remainder);
            }
        }
        return null;
    }

    private static String normalizeHeading(String text) {
        String value = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replace('’', '\'')
                .replace('‘', '\'');
        value = value.replaceAll("\\([^)]*\\)", " ");
        value = value.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        value = value.replaceAll("\\byou ll\\b", "you will");
        return value;
    }

    private static String cleanMarkdownHeading(String line) {
        return line.replaceFirst("^\\s*#{1,6}\\s*", "").trim();
    }

    private static String cleanOuterWhitespace(String line) {
        if (line == null) return "";
        return line.replace("\uFEFF", "").replace('\u00A0', ' ').trim();
    }

    private static String stripListMarker(String line) {
        String content = cleanMarkdownHeading(line);
        Matcher marker = LIST_MARKER.matcher(content);
        if (marker.find()) content = content.substring(marker.end());
        return content.trim();
    }

    private static boolean hasNumberedMarker(String line) {
        return Pattern.compile("^\\s*[\\p{N}]+\\s*[.) :]\\s*.*$").matcher(line).matches();
    }

    private static boolean looksLikeQuantity(String line) {
        return line != null && QUANTITY.matcher(line).matches();
    }

    private static boolean looksLikeInstruction(String line) {
        if (line == null) return false;
        if (BARE_NUMBERED_STEP.matcher(line).find()) return true;
        return ACTION_VERB.matcher(line).find();
    }

    private static boolean looksLikeUnknownHeading(String line) {
        String cleaned = cleanMarkdownHeading(line);
        return line.trim().startsWith("#")
                || cleaned.matches("(?iu)^[\\p{L}][\\p{L}\\p{N} _'’/-]{0,31}:.*$");
    }

    private enum Section { NONE, INGREDIENTS, INSTRUCTIONS, LEFTOVERS }

    private static final class HeadingMatch {
        final Section section;
        final String remainder;

        HeadingMatch(Section section, String remainder) {
            this.section = section;
            this.remainder = remainder;
        }
    }

    private static final class Builder {
        String title = "";
        final List<String> ingredients = new ArrayList<>();
        final List<String> instructions = new ArrayList<>();
        final List<String> leftovers = new ArrayList<>();

        ParsedRecipe build() {
            return new ParsedRecipe(title, ingredients, instructions, leftovers);
        }
    }

    public static final class ParsedRecipe {
        private final String title;
        private final List<String> ingredients;
        private final List<String> instructions;
        private final List<String> leftovers;

        ParsedRecipe(String title, List<String> ingredients, List<String> instructions,
                     List<String> leftovers) {
            this.title = title == null ? "" : title;
            this.ingredients = Collections.unmodifiableList(new ArrayList<>(ingredients));
            this.instructions = Collections.unmodifiableList(new ArrayList<>(instructions));
            this.leftovers = Collections.unmodifiableList(new ArrayList<>(leftovers));
        }

        public String getTitle() { return title; }
        public List<String> getIngredients() { return ingredients; }
        public List<String> getInstructions() { return instructions; }
        public List<String> getLeftovers() { return leftovers; }
        public String getIngredientsText() { return String.join("\n", ingredients); }
        public String getInstructionsText() { return String.join("\n", instructions); }
        public String getLeftoversText() { return String.join("\n", leftovers); }

        public boolean isEmpty() {
            return title.isEmpty() && ingredients.isEmpty()
                    && instructions.isEmpty() && leftovers.isEmpty();
        }
    }
}
