// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.graphics.Typeface;
import android.text.Spanned;
import android.text.style.BulletSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class MarkdownTextRendererTest {

    @Test
    public void rendersHeadingsBulletsAndInlineStyles() {
        CharSequence rendered = MarkdownTextRenderer.render(
                "# Tadka\n- Heat **ghee** well\n- Add *hing*\nSimmer `low` for 5 minutes", 12);
        assertEquals("Tadka\nHeat ghee well\nAdd hing\nSimmer low for 5 minutes",
                rendered.toString());
        Spanned spanned = (Spanned) rendered;
        assertTrue(spanned.getSpans(0, spanned.length(), RelativeSizeSpan.class).length == 1);
        assertTrue(spanned.getSpans(0, spanned.length(), BulletSpan.class).length == 2);
        StyleSpan[] styles = spanned.getSpans(0, spanned.length(), StyleSpan.class);
        boolean bold = false;
        boolean italic = false;
        for (StyleSpan style : styles) {
            bold |= style.getStyle() == Typeface.BOLD;
            italic |= style.getStyle() == Typeface.ITALIC;
        }
        assertTrue(bold);
        assertTrue(italic);
        assertTrue(spanned.getSpans(0, spanned.length(), TypefaceSpan.class).length == 1);
    }

    @Test
    public void rawHtmlStaysLiteralText() {
        CharSequence rendered = MarkdownTextRenderer.render(
                "Use <b>fresh</b> hing &amp; <script>alert(1)</script>", 12);
        assertEquals("Use <b>fresh</b> hing &amp; <script>alert(1)</script>",
                rendered.toString());
        assertEquals(0, ((Spanned) rendered)
                .getSpans(0, rendered.length(), StyleSpan.class).length);
    }

    @Test
    public void unmatchedMarkersAndPlainWordsStayAsTyped() {
        assertEquals("Add **ghee and stir", MarkdownTextRenderer.toPlainText("Add **ghee and stir"));
        assertEquals("snake_case_name", MarkdownTextRenderer.toPlainText("snake_case_name"));
        assertEquals("2*3 spoons", MarkdownTextRenderer.toPlainText("2*3 spoons"));
        assertEquals("Step 1. Boil", MarkdownTextRenderer.toPlainText("Step 1. Boil"));
    }

    @Test
    public void linksKeepLabelAndAddressAndQuotesRender() {
        assertEquals("Watch (https://example.com/dal) first",
                MarkdownTextRenderer.toPlainText("[Watch](https://example.com/dal) first"));
        assertEquals("Maa says rest it",
                MarkdownTextRenderer.toPlainText("> Maa says **rest** it"));
    }

    @Test
    public void nullAndEmptyRenderEmpty() {
        assertEquals("", MarkdownTextRenderer.render(null, 12).toString());
        assertEquals("", MarkdownTextRenderer.toPlainText(""));
    }
}
