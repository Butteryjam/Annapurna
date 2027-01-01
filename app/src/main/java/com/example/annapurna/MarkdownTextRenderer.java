// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BulletSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders a small Markdown subset for recipe notes and steps: headings
 * (#, ##, ###), bullet lines (-, *), blockquotes (&gt;), bold (**text**
 * and __text__), italic (*text* and _text_), inline code (`text`) and
 * links ([text](url), shown as text with the address kept beside it).
 *
 * Raw HTML is never interpreted. The result is built as plain text with
 * spans, so markup such as &lt;b&gt; in a note stays visible exactly as
 * written instead of turning into formatting. That is the escaping this
 * renderer relies on; there is no HTML parsing step to inject into.
 * Unmatched markers are left as typed.
 */
public final class MarkdownTextRenderer {

    private static final Pattern HEADING = Pattern.compile("^(#{1,3})\\s+(.*)$");
    private static final Pattern BULLET = Pattern.compile("^[-*]\\s+(.*)$");
    private static final Pattern BLOCKQUOTE = Pattern.compile("^>\\s?(.*)$");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\(([^)\\s]+)\\)");
    private static final Pattern BOLD = Pattern.compile("(\\*\\*|__)(.+?)\\1");
    private static final Pattern CODE = Pattern.compile("`([^`]+)`");
    // Single markers, not part of a word, so snake_case and 2*3 stay plain.
    private static final Pattern ITALIC = Pattern.compile(
            "(?<![\\w*])(\\*|_)([^*_]+?)\\1(?![\\w*])");

    private MarkdownTextRenderer() {
    }

    /**
     * Renders markdown to styled text. bulletGapPx is the hanging indent
     * for bullet lines, in pixels, so the caller can scale it by density.
     */
    public static CharSequence render(String markdown, int bulletGapPx) {
        if (markdown == null || markdown.isEmpty()) return "";
        SpannableStringBuilder out = new SpannableStringBuilder();
        String[] lines = markdown.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].replace("\r", "");
            if (i > 0) out.append('\n');
            int lineStart = out.length();

            Matcher heading = HEADING.matcher(line.trim());
            Matcher bullet = BULLET.matcher(line.trim());
            Matcher quote = BLOCKQUOTE.matcher(line.trim());
            if (heading.matches()) {
                appendInline(out, heading.group(2).trim());
                float size = heading.group(1).length() == 1 ? 1.3f
                        : heading.group(1).length() == 2 ? 1.2f : 1.1f;
                span(out, new StyleSpan(Typeface.BOLD), lineStart);
                span(out, new RelativeSizeSpan(size), lineStart);
            } else if (bullet.matches()) {
                appendInline(out, bullet.group(1).trim());
                if (out.length() > lineStart) {
                    out.setSpan(new BulletSpan(Math.max(0, bulletGapPx)),
                            lineStart, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            } else if (quote.matches()) {
                appendInline(out, quote.group(1).trim());
                span(out, new StyleSpan(Typeface.ITALIC), lineStart);
            } else {
                appendInline(out, line);
            }
        }
        return out;
    }

    /** Plain text with the subset markers removed, for TalkBack and read aloud. */
    public static String toPlainText(String markdown) {
        return render(markdown, 0).toString();
    }

    private static void span(SpannableStringBuilder out, Object span, int start) {
        if (out.length() > start) {
            out.setSpan(span, start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    /**
     * Appends one line, applying inline styles. Links are flattened first
     * so their text can still carry bold or italic; the address is kept in
     * brackets after the text so nothing the author wrote is hidden.
     */
    private static void appendInline(SpannableStringBuilder out, String line) {
        String text = flattenLinks(line);
        int base = out.length();
        // Bold and code first; record their ranges, then italic only
        // outside them so **text** is not also read as *text*.
        StringBuilder plain = new StringBuilder(text.length());
        // Map from plain index back to a span to apply, built as we strip markers.
        java.util.List<int[]> boldRanges = new java.util.ArrayList<>();
        java.util.List<int[]> codeRanges = new java.util.ArrayList<>();
        int cursor = 0;
        while (cursor < text.length()) {
            Matcher bold = BOLD.matcher(text).region(cursor, text.length());
            Matcher code = CODE.matcher(text).region(cursor, text.length());
            boolean boldFound = bold.find();
            boolean codeFound = code.find();
            if (!boldFound && !codeFound) break;
            Matcher next = boldFound && (!codeFound || bold.start() <= code.start()) ? bold : code;
            plain.append(text, cursor, next.start());
            int rangeStart = plain.length();
            plain.append(next.group(next == bold ? 2 : 1));
            (next == bold ? boldRanges : codeRanges).add(new int[]{rangeStart, plain.length()});
            cursor = next.end();
        }
        plain.append(text, cursor, text.length());

        String plainText = plain.toString();
        // Italic markers survive in plainText; strip them and note ranges.
        StringBuilder finalText = new StringBuilder(plainText.length());
        java.util.List<int[]> italicRanges = new java.util.ArrayList<>();
        int[] indexMap = new int[plainText.length() + 1];
        Matcher italic = ITALIC.matcher(plainText);
        int pos = 0;
        while (italic.find()) {
            if (overlaps(codeRanges, italic.start(), italic.end())) {
                continue;
            }
            for (int i = pos; i < italic.start(); i++) {
                indexMap[i] = finalText.length();
                finalText.append(plainText.charAt(i));
            }
            int rangeStart = finalText.length();
            for (int i = italic.start(2); i < italic.end(2); i++) {
                indexMap[i] = finalText.length();
                finalText.append(plainText.charAt(i));
            }
            italicRanges.add(new int[]{rangeStart, finalText.length()});
            pos = italic.end();
        }
        for (int i = pos; i < plainText.length(); i++) {
            indexMap[i] = finalText.length();
            finalText.append(plainText.charAt(i));
        }
        indexMap[plainText.length()] = finalText.length();

        out.append(finalText);
        for (int[] range : boldRanges) {
            out.setSpan(new StyleSpan(Typeface.BOLD),
                    base + indexMap[range[0]], base + indexMap[range[1]],
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        for (int[] range : codeRanges) {
            out.setSpan(new TypefaceSpan("monospace"),
                    base + indexMap[range[0]], base + indexMap[range[1]],
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        for (int[] range : italicRanges) {
            out.setSpan(new StyleSpan(Typeface.ITALIC),
                    base + range[0], base + range[1],
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private static boolean overlaps(java.util.List<int[]> ranges, int start, int end) {
        for (int[] range : ranges) {
            if (start < range[1] && end > range[0]) return true;
        }
        return false;
    }

    private static String flattenLinks(String line) {
        Matcher matcher = LINK.matcher(line);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String label = matcher.group(1);
            String url = matcher.group(2);
            String replacement = label.equals(url) ? label : label + " (" + url + ")";
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
