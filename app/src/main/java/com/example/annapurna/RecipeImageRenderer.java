// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Draws a recipe as one or more PNG pictures for sharing, in the colors of
 * the current app theme. Text is wrapped and measured first, then
 * {@link RecipeImagePageSplitter} picks the pages, so a long recipe becomes
 * more pictures instead of smaller or clipped text.
 *
 * All sizes are plain pixels, so the font size and the screen density of the
 * phone do not change the picture.
 */
final class RecipeImageRenderer {

    static final int PAGE_WIDTH = 1080;
    static final int MAX_PAGE_HEIGHT = 1920;
    static final int MARGIN = 64;

    private static final int HEADER_PADDING = 44;
    /** Height of the strip with the dish name on page 2 and later. */
    private static final int NAME_STRIP_HEIGHT = 96;
    private static final int TOP_SPACE = NAME_STRIP_HEIGHT + 48;
    private static final int FOOTER_HEIGHT = 128;
    private static final int SMALL_TEXT_SIZE = 34;
    private static final int BULLET_WIDTH = 44;
    private static final int STEP_NUMBER_WIDTH = 78;
    private static final float LINE_SPACING = 1.15f;
    /** A paragraph up to this many lines is never cut across two pages. */
    private static final int MAX_LINES_KEPT_TOGETHER = 5;

    private static final String BULLET = "\u2022";
    /** A step number ("1." or "2)") or a bullet that the cook typed at the start of a step. */
    private static final Pattern TYPED_MARKER = Pattern.compile("(?:(\\p{Nd}{1,2}[.)])|[-*\u2022])\\s");

    enum Style {
        TITLE(68, true, 0),
        SUBTITLE(40, false, 16),
        SECTION(52, true, 92),
        GROUP(42, true, 36),
        BODY(42, false, 18);

        final int textSize;
        final boolean bold;
        final int gapAbove;

        Style(int textSize, boolean bold, int gapAbove) {
            this.textSize = textSize;
            this.bold = bold;
            this.gapAbove = gapAbove;
        }

        boolean isHeader() {
            return this == TITLE || this == SUBTITLE;
        }

        boolean isHeading() {
            return this == SECTION || this == GROUP;
        }
    }

    /** A piece of recipe text, before it is measured. */
    static final class Paragraph {
        final Style style;
        /** Bullet or step number drawn to the left of the text, or null. */
        final String marker;
        final CharSequence text;

        Paragraph(Style style, String marker, CharSequence text) {
            this.style = style;
            this.marker = marker;
            this.text = text;
        }
    }

    /** One measured line, and where to find it in the layout of its paragraph. */
    private static final class Line extends RecipeImagePageSplitter.Row {
        final Paragraph paragraph;
        final StaticLayout layout;
        final int index;

        Line(Paragraph paragraph, StaticLayout layout, int index, int gapAbove, boolean keepWithNext) {
            super(layout.getLineBottom(index) - layout.getLineTop(index), gapAbove, keepWithNext);
            this.paragraph = paragraph;
            this.layout = layout;
            this.index = index;
        }
    }

    private final String dishName;
    private final String footer;
    private final Locale locale;
    private final int backgroundColor;
    private final int headerColor;
    private final int headerTextColor;
    private final int textColor;
    private final int mutedTextColor;
    private final int accentColor;
    private final int dividerColor;
    private final List<Line> lines = new ArrayList<>();

    /** The context must be the activity, because it carries the theme and the language. */
    RecipeImageRenderer(Context context, RecipeEntity recipe, int servings, boolean useMetricUnits) {
        dishName = RecipeDetailHelper.hasText(recipe.getName()) ? recipe.getName().trim() : "";
        footer = context.getString(R.string.share_footer);
        locale = context.getResources().getConfiguration().getLocales().get(0);
        backgroundColor = ThemeHelper.resolveColorAttr(context, R.attr.kitchenBg);
        headerColor = ThemeHelper.resolveColorAttr(context, R.attr.kitchenPrimaryContainer);
        headerTextColor = ThemeHelper.resolveColorAttr(context, R.attr.kitchenOnPrimaryContainer);
        textColor = ThemeHelper.resolveColorAttr(context, R.attr.kitchenTextMain);
        mutedTextColor = ThemeHelper.resolveColorAttr(context, R.attr.kitchenTextSecondary);
        accentColor = ThemeHelper.resolveColorAttr(context, R.attr.kitchenAccent);
        dividerColor = ThemeHelper.resolveColorAttr(context, R.attr.kitchenOutline);
        for (Paragraph paragraph : paragraphsFor(context, recipe, servings, useMetricUnits)) {
            measure(paragraph);
        }
    }

    /** The text of the picture, from top to bottom. Missing details are left out, label included. */
    static List<Paragraph> paragraphsFor(
            Context context, RecipeEntity recipe, int servings, boolean useMetricUnits) {
        List<Paragraph> paragraphs = new ArrayList<>();
        if (RecipeDetailHelper.hasText(recipe.getName())) {
            paragraphs.add(new Paragraph(Style.TITLE, null, recipe.getName().trim()));
        }
        if (RecipeDetailHelper.hasText(recipe.getChef())) {
            paragraphs.add(new Paragraph(Style.SUBTITLE, null,
                    context.getString(R.string.label_chef_prefix, recipe.getChef().trim())));
        }
        List<String> details = new ArrayList<>();
        if (recipe.getPrepTimeMinutes() > 0) {
            details.add(context.getString(R.string.meta_prep_mins, recipe.getPrepTimeMinutes()));
        }
        if (recipe.getCookTimeMinutes() > 0) {
            details.add(context.getString(R.string.meta_cook_mins, recipe.getCookTimeMinutes()));
        }
        details.add(context.getResources().getQuantityString(
                R.plurals.servings_count_plurals, servings, servings));
        paragraphs.add(new Paragraph(Style.SUBTITLE, null, RecipeDetailHelper.joinMetaParts(details)));

        addIngredients(paragraphs, context, recipe, servings, useMetricUnits);
        addSteps(paragraphs, context, recipe);
        return paragraphs;
    }

    private static void addIngredients(List<Paragraph> paragraphs, Context context,
                                       RecipeEntity recipe, int servings, boolean useMetricUnits) {
        // Both lists have one entry per ingredient line, in the same order.
        List<String> typed = RecipeScalerUtil.parseIngredientLines(recipe.getIngredients());
        List<String> scaled = RecipeDetailHelper.scaledIngredientLines(
                recipe.getIngredients(), recipe.getServings(), servings, useMetricUnits);
        if (typed.isEmpty()) return;
        paragraphs.add(new Paragraph(Style.SECTION, null,
                context.getString(R.string.paste_recipe_ingredients_field)));
        for (int i = 0; i < typed.size(); i++) {
            if (UiPolishHelper.isIngredientGroupHeading(typed.get(i))) {
                paragraphs.add(new Paragraph(Style.GROUP, null,
                        UiPolishHelper.formatIngredientGroupHeader(typed.get(i))));
            } else {
                paragraphs.add(new Paragraph(Style.BODY, BULLET, scaled.get(i)));
            }
        }
    }

    private static void addSteps(List<Paragraph> paragraphs, Context context, RecipeEntity recipe) {
        List<String> steps = RecipeScalerUtil.parseInstructionSteps(recipe.getInstructions(), null);
        if (steps.isEmpty()) return;
        paragraphs.add(new Paragraph(Style.SECTION, null,
                context.getString(R.string.paste_recipe_instructions_field)));
        for (String step : steps) {
            String marker = null;
            String text = step;
            Matcher typed = TYPED_MARKER.matcher(step);
            if (typed.lookingAt()) {
                marker = typed.group(1) != null ? typed.group(1) : BULLET;
                text = step.substring(typed.end()).trim();
            }
            paragraphs.add(new Paragraph(Style.BODY, marker, MarkdownTextRenderer.render(text, 0)));
        }
    }

    /** Wraps a paragraph to the page width and adds its lines to {@link #lines}. */
    private void measure(Paragraph paragraph) {
        StaticLayout.Builder builder = StaticLayout.Builder
                .obtain(paragraph.text, 0, paragraph.text.length(), paintFor(paragraph.style),
                        PAGE_WIDTH - MARGIN - textLeft(paragraph))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(0, LINE_SPACING);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Hindi, Tamil and other scripts use taller fonts; give their lines the room they need.
            builder.setUseLineSpacingFromFallbacks(true);
        }
        StaticLayout layout = builder.build();
        int count = layout.getLineCount();
        for (int i = 0; i < count; i++) {
            boolean last = i == count - 1;
            // A short paragraph stays whole. A long one may be cut, but never leaves one line alone.
            boolean keepWithNext = last
                    ? paragraph.style.isHeading()
                    : count <= MAX_LINES_KEPT_TOGETHER || i == 0 || i == count - 2;
            lines.add(new Line(paragraph, layout, i, i == 0 ? paragraph.style.gapAbove : 0, keepWithNext));
        }
    }

    private TextPaint paintFor(Style style) {
        int color = style.isHeader() ? headerTextColor : style.isHeading() ? accentColor : textColor;
        return textPaint(style.textSize, style.bold, color);
    }

    private static TextPaint textPaint(int textSize, boolean bold, int color) {
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(textSize);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setColor(color);
        return paint;
    }

    private static int textLeft(Paragraph paragraph) {
        if (paragraph.marker == null) return MARGIN;
        return MARGIN + (BULLET.equals(paragraph.marker) ? BULLET_WIDTH : STEP_NUMBER_WIDTH);
    }

    /**
     * Saves the pictures in the folder, in page order, after removing the ones
     * from the last share. Each page is drawn, saved and freed before the next
     * one, so only one bitmap is in memory. If a page fails, none are kept.
     */
    List<File> writePages(File folder) throws IOException {
        deletePictures(folder);
        if (!folder.isDirectory() && !folder.mkdirs()) {
            throw new IOException("Could not create the recipe picture folder");
        }
        List<Integer> starts = RecipeImagePageSplitter.pageStarts(
                lines, MAX_PAGE_HEIGHT - TOP_SPACE - FOOTER_HEIGHT);
        // A new name for every share, so no app shows an old picture from its own cache.
        String baseName = "recipe_" + System.currentTimeMillis() + "_";
        List<File> files = new ArrayList<>();
        boolean complete = false;
        try {
            for (int page = 0; page < starts.size(); page++) {
                int end = page + 1 < starts.size() ? starts.get(page + 1) : lines.size();
                Bitmap bitmap = drawPage(starts.get(page), end, page + 1, starts.size());
                File file = new File(folder, baseName + (page + 1) + ".png");
                try (OutputStream out = new FileOutputStream(file)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        throw new IOException("Could not save recipe picture " + (page + 1));
                    }
                } finally {
                    bitmap.recycle();
                }
                files.add(file);
            }
            complete = true;
        } finally {
            if (!complete) deletePictures(folder);
        }
        return files;
    }

    private static void deletePictures(File folder) {
        File[] old = folder.listFiles();
        if (old == null) return;
        for (File file : old) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }

    /** Draws the lines from first up to, but not including, end. */
    private Bitmap drawPage(int first, int end, int pageNumber, int pageCount) {
        boolean firstPage = pageNumber == 1;
        int top = firstPage ? HEADER_PADDING : TOP_SPACE;
        int headerBottom = firstPage ? 0 : NAME_STRIP_HEIGHT;
        int textBottom = top;
        for (int i = first; i < end; i++) {
            Line line = lines.get(i);
            textBottom += (i == first ? 0 : line.gapAbove) + line.height;
            if (line.paragraph.style.isHeader()) headerBottom = textBottom + HEADER_PADDING;
        }
        int height = Math.max(textBottom, headerBottom) + FOOTER_HEIGHT;

        Bitmap bitmap = Bitmap.createBitmap(PAGE_WIDTH, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(backgroundColor);
        Paint fill = new Paint();
        fill.setColor(headerColor);
        canvas.drawRect(0, 0, PAGE_WIDTH, headerBottom, fill);
        if (!firstPage) drawNameStrip(canvas);
        drawLines(canvas, first, end, top);
        drawFooter(canvas, height, pageNumber, pageCount);
        return bitmap;
    }

    private void drawLines(Canvas canvas, int first, int end, int top) {
        int y = top;
        int i = first;
        while (i < end) {
            Line line = lines.get(i);
            if (i > first) y += line.gapAbove;
            // Draw all lines of one paragraph that are on this page together.
            int next = i;
            int blockHeight = 0;
            while (next < end && lines.get(next).layout == line.layout) {
                blockHeight += lines.get(next).height;
                next++;
            }
            int left = textLeft(line.paragraph);
            if (line.paragraph.marker != null && line.index == 0) {
                TextPaint paint = textPaint(line.paragraph.style.textSize, true, accentColor);
                canvas.drawText(line.paragraph.marker, MARGIN, y + line.layout.getLineBaseline(0), paint);
            }
            canvas.save();
            if (next - i < line.layout.getLineCount()) {
                // The other lines of this paragraph belong to another page, so hide them here.
                canvas.clipRect(0, y, PAGE_WIDTH, y + blockHeight);
            }
            canvas.translate(left, y - line.layout.getLineTop(line.index));
            line.layout.draw(canvas);
            canvas.restore();
            y += blockHeight;
            i = next;
        }
    }

    /** Dish name on page 2 and later, so a picture still makes sense on its own. */
    private void drawNameStrip(Canvas canvas) {
        TextPaint paint = textPaint(SMALL_TEXT_SIZE, true, headerTextColor);
        CharSequence name = TextUtils.ellipsize(
                dishName, paint, PAGE_WIDTH - 2 * MARGIN, TextUtils.TruncateAt.END);
        canvas.drawText(name, 0, name.length(), MARGIN, centeredBaseline(0, NAME_STRIP_HEIGHT, paint), paint);
    }

    private void drawFooter(Canvas canvas, int pageHeight, int pageNumber, int pageCount) {
        int top = pageHeight - NAME_STRIP_HEIGHT;
        Paint line = new Paint();
        line.setColor(dividerColor);
        canvas.drawRect(MARGIN, top, PAGE_WIDTH - MARGIN, top + 2, line);
        TextPaint paint = textPaint(SMALL_TEXT_SIZE, false, mutedTextColor);
        float baseline = centeredBaseline(top, pageHeight, paint);
        canvas.drawText(footer, MARGIN, baseline, paint);
        if (pageCount > 1) {
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(String.format(locale, "%d/%d", pageNumber, pageCount),
                    PAGE_WIDTH - MARGIN, baseline, paint);
        }
    }

    private static float centeredBaseline(int top, int bottom, Paint paint) {
        return (top + bottom - paint.ascent() - paint.descent()) / 2f;
    }
}
