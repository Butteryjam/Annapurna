// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Fetches and merges structured recipe metadata from YouTube, Instagram, and recipe web pages.
 */
public final class AddRecipeImportHelper {

    private static final String DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36";

    private AddRecipeImportHelper() {
    }

    /**
     * Downloads and parses recipe details for a normalized HTTP/HTTPS URL on a background thread.
     */
    public static WebRecipeParserUtil.ParsedWebRecipe fetchAndParseRecipe(String cleanUrl, String source)
            throws Exception {
        WebRecipeParserUtil.ParsedWebRecipe parsed = new WebRecipeParserUtil.ParsedWebRecipe();
        if (cleanUrl == null || cleanUrl.isEmpty()) {
            return parsed;
        }

        if (LinkParserUtil.SOURCE_YOUTUBE.equals(source)) {
            String ytId = LinkParserUtil.extractYouTubeId(cleanUrl);
            String oEmbedUrl = LinkParserUtil.getYouTubeOEmbedUrl(cleanUrl);
            if (oEmbedUrl != null) {
                try {
                    String oEmbedJson = fetchUrlBody(oEmbedUrl, 50_000, null);
                    parsed = WebRecipeParserUtil.parseYouTubeOEmbedJson(oEmbedJson, ytId);
                } catch (Exception ignored) {
                }
            }
            String watchUrl = ytId != null ? LinkParserUtil.getCanonicalYouTubeUrl(ytId) + "&hl=en" : cleanUrl;
            try {
                String ytHtml = fetchUrlBody(watchUrl, 1_200_000, null);
                WebRecipeParserUtil.ParsedWebRecipe htmlParsed = WebRecipeParserUtil.parseYouTubeHtml(ytHtml, ytId);
                mergeParsedRecipe(parsed, htmlParsed);
            } catch (Exception ignored) {
            }
        } else if (LinkParserUtil.SOURCE_INSTAGRAM.equals(source)) {
            String igUrl = LinkParserUtil.buildCleanInstagramPostUrl(cleanUrl);
            try {
                String igHtml = fetchUrlBody(
                        igUrl,
                        500_000,
                        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
                );
                parsed = WebRecipeParserUtil.parseInstagramHtml(igHtml);
            } catch (Exception ignored) {
            }
            if (parsed.chef.isEmpty() || parsed.name.isEmpty() || (!parsed.hasRichDetails && parsed.notes.isEmpty())) {
                String embedUrl = LinkParserUtil.getInstagramEmbedCaptionedUrl(cleanUrl);
                if (!embedUrl.isEmpty()) {
                    try {
                        String embedHtml = fetchUrlBody(embedUrl, 500_000, null);
                        WebRecipeParserUtil.ParsedWebRecipe embedParsed = WebRecipeParserUtil.parseInstagramHtml(embedHtml);
                        mergeParsedRecipe(parsed, embedParsed);
                    } catch (Exception ignored) {
                    }
                }
            }
        } else {
            String html = fetchUrlBody(cleanUrl, 450_000, null);
            parsed = WebRecipeParserUtil.parseHtml(html);
        }
        return parsed;
    }

    public static void mergeParsedRecipe(
            WebRecipeParserUtil.ParsedWebRecipe target,
            WebRecipeParserUtil.ParsedWebRecipe source
    ) {
        if (target == null || source == null) return;
        if (target.name.isEmpty()) target.name = source.name;
        if (target.chef.isEmpty()) target.chef = source.chef;
        if (target.thumbnailUrl.isEmpty()) target.thumbnailUrl = source.thumbnailUrl;
        if (target.ingredients.isEmpty()) target.ingredients = source.ingredients;
        if (target.instructions.isEmpty()) target.instructions = source.instructions;
        if (target.notes.isEmpty()) target.notes = source.notes;
        if (target.servings == 0) target.servings = source.servings;
        if (target.prepTimeMinutes == 0) target.prepTimeMinutes = source.prepTimeMinutes;
        if (target.cookTimeMinutes == 0) target.cookTimeMinutes = source.cookTimeMinutes;
        if (target.category.isEmpty()) target.category = source.category;
        target.hasRichDetails = !target.ingredients.isEmpty()
                || !target.instructions.isEmpty()
                || target.prepTimeMinutes > 0
                || target.cookTimeMinutes > 0
                || !target.notes.isEmpty();
    }

    private static String fetchUrlBody(String targetUrl, int maxChars, String customUserAgent) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(targetUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setInstanceFollowRedirects(true);
            String ua = (customUserAgent != null && !customUserAgent.isEmpty())
                    ? customUserAgent
                    : DEFAULT_USER_AGENT;
            conn.setRequestProperty("User-Agent", ua);
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9");

            int status = conn.getResponseCode();
            if (status >= 400) {
                return "";
            }
            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null && body.length() < maxChars) {
                    body.append(line).append("\n");
                }
            }
            return body.toString();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
