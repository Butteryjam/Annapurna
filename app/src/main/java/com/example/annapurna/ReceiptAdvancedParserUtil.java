// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Advanced offline receipt parsing and intelligence helpers (features 6 and
 * 14 to 33): store templates, header column anchoring, printed EXP/BB/PKD
 * package date math, brand noise stripping, persistent user alias learning,
 * suspicious price sanity checks, regional digit normalization, weighing scale
 * sticker parsing, combo split hints, confidence scoring, text only scan
 * history, custom shelf life overrides, and grocery list match discovery.
 */
public final class ReceiptAdvancedParserUtil {

    private static final String PREFS_RECEIPT_PRO = "annapurna_receipt_pro_v1";
    private static final String KEY_LEARNED_ALIASES = "learned_aliases";
    private static final String KEY_SCAN_HISTORY = "scan_history";
    private static final String KEY_SHELF_LIFE = "category_shelf_life";

    private static final Pattern WEIGH_STICKER_PATTERN = Pattern.compile(
            "^\\s{0,6}([\\p{L}][\\p{L}\\s]{1,36}?)\\s{1,6}(\\d+(?:\\.\\d{1,3})?)\\s{0,3}(kg|g|gm|gms)\\s{0,4}(?:@|x)\\s{0,4}(?:₹|rs\\.?)?\\s{0,3}(\\d+(?:\\.\\d{1,2})?)\\s{0,4}(?:=|rs\\.?)?\\s{0,4}(?:₹|rs\\.?)?\\s{0,3}(\\d+(?:\\.\\d{1,2})?)?\\s{0,6}$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern EXP_DATE_DMY_PATTERN = Pattern.compile(
            "(?i)(?:exp(?:iry)?|use\\s{0,2}by|best\\s{0,2}before|bb)\\s{0,3}[:.\\-]?\\s{0,3}(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{2,4})");
    private static final Pattern EXP_DATE_MY_PATTERN = Pattern.compile(
            "(?i)(?:exp(?:iry)?|use\\s{0,2}by|best\\s{0,2}before|bb)\\s{0,3}[:.\\-]?\\s{0,3}(\\d{1,2})[/\\-.](\\d{4})");
    private static final Pattern EXP_DATE_TEXT_MONTH_PATTERN = Pattern.compile(
            "(?i)(?:exp(?:iry)?|use\\s{0,2}by|best\\s{0,2}before|bb)\\s{0,3}[:.\\-]?\\s{0,3}(\\d{1,2})\\s{1,2}(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]{0,6}\\s{1,2}(\\d{2,4})");
    private static final Pattern PKD_DATE_PATTERN = Pattern.compile(
            "(?i)(?:pkd|mfg|packed)\\s{0,3}[:.\\-]?\\s{0,3}(\\d{1,2})[/\\-.](\\d{1,2})[/\\-.](\\d{2,4})");
    private static final Pattern BEST_BEFORE_OFFSET_PATTERN = Pattern.compile(
            "(?i)best\\s{1,3}before\\s{1,3}(\\d{1,3})\\s{1,2}(day|days|week|weeks|month|months|year|years)");

    private static final Pattern FOOTER_ANCHOR_PATTERN = Pattern.compile(
            "(?i)^\\s{0,6}(?:sub\\s{0,2}total|grand\\s{0,2}total|net\\s{0,2}payable|tax\\s{0,2}summary|gst\\s{0,2}summary|cgst\\s{1,4}\\d|amount\\s{1,2}paid|thank\\s{1,2}you\\s{1,2}for\\s{1,2}shopping)");

    private static final Pattern BRAND_PREFIX_PATTERN = Pattern.compile(
            "(?i)^(?:aashirvaad|amul|mother\\s{1,2}dairy|fortune|tata|patanjali|mtr|mdh|everest|catch|britannia|parle|sunfeast|nestle|maggi|kissan|dabur|haldiram(?:'s)?|organic\\s{1,2}tattva|24\\s{1,2}mantra|bb\\s{1,2}royal|dmart\\s{1,2}premia|safal|saffola|sundrop|dhara|gowardhan|nandini|heritage|milky\\s{1,2}mist|fresh\\s{1,2}to\\s{1,2}home|licious|shudh\\s{1,2}chakki|taaza|gold|toned)\\s+");

    private static final Pattern QTY_MULT_UNIT_PATTERN = Pattern.compile(
            "^(\\d{1,3})\\s{0,2}[xX]\\s{0,2}(\\d+(?:\\.\\d+)?)\\s{0,2}(g|gm|gms|ml|kg|l)$",
            Pattern.CASE_INSENSITIVE);

    private static final List<String> STORE_TEMPLATES = Arrays.asList(
            "Blinkit", "Zepto", "Instamart", "DMart", "BigBasket", "JioMart", "Reliance Smart"
    );

    private ReceiptAdvancedParserUtil() {
    }

    // #14 Store Template Detection
    public enum StoreTemplate {
        GENERIC, BLINKIT, ZEPTO, INSTAMART, DMART, BIGBASKET, JIOMART, RELIANCE_SMART
    }

    @NonNull
    public static StoreTemplate detectStoreTemplate(@Nullable String rawText) {
        if (rawText == null || rawText.isEmpty()) return StoreTemplate.GENERIC;
        String lower = rawText.toLowerCase(Locale.ROOT);
        for (String name : STORE_TEMPLATES) {
            if (lower.contains(name.toLowerCase(Locale.ROOT))) {
                switch (name) {
                    case "Blinkit": return StoreTemplate.BLINKIT;
                    case "Zepto": return StoreTemplate.ZEPTO;
                    case "Instamart": return StoreTemplate.INSTAMART;
                    case "DMart": return StoreTemplate.DMART;
                    case "BigBasket": return StoreTemplate.BIGBASKET;
                    case "JioMart": return StoreTemplate.JIOMART;
                    case "Reliance Smart": return StoreTemplate.RELIANCE_SMART;
                    default: break;
                }
            }
        }
        return StoreTemplate.GENERIC;
    }

    // #15 Multi row table header column anchoring
    public static final class TableColumnAnchors {
        public final boolean found;
        public final int qtyX;
        public final int rateX;
        public final int amountX;

        public TableColumnAnchors(boolean found, int qtyX, int rateX, int amountX) {
            this.found = found;
            this.qtyX = qtyX;
            this.rateX = rateX;
            this.amountX = amountX;
        }
    }

    @NonNull
    public static TableColumnAnchors detectTableColumnAnchors(
            @Nullable List<ReceiptOcrEnhancerUtil.PositionedLine> lines) {
        if (lines == null || lines.isEmpty()) return new TableColumnAnchors(false, -1, -1, -1);
        int qtyX = -1, rateX = -1, amtX = -1;
        for (ReceiptOcrEnhancerUtil.PositionedLine l : lines) {
            if (l == null) continue;
            String low = l.text.toLowerCase(Locale.ROOT);
            if (low.contains("qty") && qtyX < 0) qtyX = l.left;
            if ((low.contains("rate") || low.contains("mrp")) && rateX < 0) rateX = l.left;
            if ((low.contains("amt") || low.contains("amount") || low.contains("total")) && amtX < 0) amtX = l.left;
        }
        boolean found = qtyX >= 0 || amtX >= 0;
        return new TableColumnAnchors(found, qtyX, rateX, amtX);
    }

    // #23 Devanagari & Regional Digit Normalization
    @NonNull
    public static String normalizeRegionalDigits(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '\u0966' && ch <= '\u096F') sb.append((char) ('0' + (ch - '\u0966'))); // Devanagari
            else if (ch >= '\u0AE6' && ch <= '\u0AEF') sb.append((char) ('0' + (ch - '\u0AE6'))); // Gujarati
            else if (ch >= '\u09E6' && ch <= '\u09EF') sb.append((char) ('0' + (ch - '\u09E6'))); // Bengali
            else if (ch >= '\u0BE6' && ch <= '\u0BEF') sb.append((char) ('0' + (ch - '\u0BE6'))); // Tamil
            else sb.append(ch);
        }
        return sb.toString();
    }

    // #22 GST Summary & Footer Cutoff
    @NonNull
    public static String trimAfterFooterAnchor(@Nullable String rawBillText) {
        if (rawBillText == null || rawBillText.isEmpty()) return "";
        String[] lines = rawBillText.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        StringBuilder out = new StringBuilder();
        int nonEmptySeen = 0;
        for (String line : lines) {
            if (!line.trim().isEmpty()) {
                nonEmptySeen++;
            }
            if (nonEmptySeen >= 2 && FOOTER_ANCHOR_PATTERN.matcher(line).find()) {
                break;
            }
            if (out.length() > 0) out.append('\n');
            out.append(line);
        }
        return out.toString();
    }

    // #24 Loose Vegetable Weighing Scale Sticker Parser
    @Nullable
    public static BillTextParserUtil.ParsedBillItem parseWeighingScaleLine(@Nullable String rawLine) {
        if (rawLine == null || rawLine.trim().isEmpty()) return null;
        String norm = normalizeRegionalDigits(rawLine.trim());
        Matcher m = WEIGH_STICKER_PATTERN.matcher(norm);
        if (!m.matches()) return null;
        String name = ReceiptOcrEnhancerUtil.canonicalizeAliasIfHelpful(m.group(1).trim());
        String qty = m.group(2) + " " + m.group(3).toLowerCase(Locale.ROOT);
        double price = m.group(5) != null ? ReceiptOcrEnhancerUtil.parseIndianAmount(m.group(5)) : 0.0;
        return new BillTextParserUtil.ParsedBillItem(
                name, qty,
                ReceiptOcrEnhancerUtil.guessCategory(name),
                ReceiptOcrEnhancerUtil.suggestDefaultExpiryDays(name),
                ReceiptOcrEnhancerUtil.isLikelyNonFood(name),
                1, price);
    }

    // #17 Brand Noise Stripping
    @NonNull
    public static String stripBrandNoise(@Nullable String itemName) {
        if (itemName == null || itemName.trim().isEmpty()) return "";
        String cur = itemName.trim();
        for (int i = 0; i < 3; i++) {
            String next = BRAND_PREFIX_PATTERN.matcher(cur).replaceFirst("").trim();
            if (next.equals(cur) || next.length() < 2) break;
            cur = next;
        }
        return cur;
    }

    // #21 Weight vs Count Normalization (e.g., "2x 500g" -> "1 kg (2x 500g)")
    @NonNull
    public static String normalizeWeightOrCount(@Nullable String rawQty) {
        if (rawQty == null || rawQty.trim().isEmpty()) return GroceryGroupingHelper.PANTRY_IN_STOCK;
        String clean = rawQty.trim();
        Matcher m = QTY_MULT_UNIT_PATTERN.matcher(clean);
        if (!m.matches()) return clean;
        int count = Integer.parseInt(m.group(1));
        double perUnit = Double.parseDouble(m.group(2));
        String unit = m.group(3).toLowerCase(Locale.ROOT);
        double total = count * perUnit;
        if ((unit.equals("g") || unit.equals("gm") || unit.equals("gms")) && total >= 1000.0) {
            return String.format(Locale.ROOT, "%s kg (%s)", trimZero(total / 1000.0), clean);
        }
        if (unit.equals("ml") && total >= 1000.0) {
            return String.format(Locale.ROOT, "%s l (%s)", trimZero(total / 1000.0), clean);
        }
        return String.format(Locale.ROOT, "%s %s (%s)", trimZero(total), unit, clean);
    }

    // #16 & #20 Printed Expiry Date + MFG/Best Before Offset Math
    @Nullable
    public static Long extractPackageExpiryMillis(@Nullable String rawText, long nowMillis) {
        if (rawText == null || rawText.trim().isEmpty()) return null;
        String norm = normalizeRegionalDigits(rawText);

        Matcher dmy = EXP_DATE_DMY_PATTERN.matcher(norm);
        if (dmy.find()) {
            return toStartOfDay(
                    parseYear(dmy.group(3)),
                    Integer.parseInt(dmy.group(2)) - 1,
                    Integer.parseInt(dmy.group(1)));
        }
        Matcher txtM = EXP_DATE_TEXT_MONTH_PATTERN.matcher(norm);
        if (txtM.find()) {
            int month = monthIndex(txtM.group(2));
            if (month >= 0) {
                return toStartOfDay(parseYear(txtM.group(3)), month, Integer.parseInt(txtM.group(1)));
            }
        }
        Matcher my = EXP_DATE_MY_PATTERN.matcher(norm);
        if (my.find()) {
            int yr = Integer.parseInt(my.group(2));
            int mo = Integer.parseInt(my.group(1)) - 1;
            Calendar cal = Calendar.getInstance();
            cal.set(yr, mo, 1, 0, 0, 0);
            cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH));
            return PantryExpiryUtil.startOfDayMillis(cal.getTimeInMillis());
        }
        // #20 PKD + Best Before X days/weeks/months/years
        Matcher pkd = PKD_DATE_PATTERN.matcher(norm);
        Matcher bb = BEST_BEFORE_OFFSET_PATTERN.matcher(norm);
        if (bb.find()) {
            long base = nowMillis;
            if (pkd.find()) {
                Long pkdMs = toStartOfDay(
                        parseYear(pkd.group(3)),
                        Integer.parseInt(pkd.group(2)) - 1,
                        Integer.parseInt(pkd.group(1)));
                if (pkdMs != null) base = pkdMs;
            }
            int amount = Integer.parseInt(bb.group(1));
            String unit = bb.group(2).toLowerCase(Locale.ROOT);
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(base);
            if (unit.startsWith("day")) cal.add(Calendar.DAY_OF_YEAR, amount);
            else if (unit.startsWith("week")) cal.add(Calendar.WEEK_OF_YEAR, amount);
            else if (unit.startsWith("month")) cal.add(Calendar.MONTH, amount);
            else if (unit.startsWith("year")) cal.add(Calendar.YEAR, amount);
            return PantryExpiryUtil.startOfDayMillis(cal.getTimeInMillis());
        }
        return null;
    }

    // #19 Price Sanity Check
    public static boolean isSuspiciousPrice(@Nullable String itemName, double price) {
        if (price <= 0.0) return false;
        if (price >= 15000.0) return true;
        String low = itemName == null ? "" : itemName.toLowerCase(Locale.ROOT);
        if (low.contains("milk") && price > 400.0) return true;
        if (low.contains("coriander") || low.contains("dhaniya") || low.contains("mint")) {
            return price > 150.0;
        }
        return false;
    }

    // #25 Combo / Bundle Splitter Hints
    @NonNull
    public static List<String> suggestComboSplit(@Nullable String itemName) {
        if (itemName == null || itemName.trim().isEmpty()) return Collections.emptyList();
        String lower = itemName.toLowerCase(Locale.ROOT);
        if (lower.contains("combo") || lower.contains("kit") || lower.contains("+")) {
            String cleaned = itemName.replaceAll("(?i)\\b(?:combo|kit|pack|bundle)\\b", "").trim();
            if (cleaned.contains("+")) {
                List<String> out = new ArrayList<>();
                for (String part : cleaned.split("\\+")) {
                    String p = part.trim();
                    if (p.length() >= 2) out.add(p);
                }
                if (out.size() >= 2) return out;
            }
        }
        return Collections.emptyList();
    }

    // #26 Confidence Scoring per Parsed Row
    public enum ConfidenceLevel {
        HIGH, MEDIUM, LOW
    }

    @NonNull
    public static ConfidenceLevel scoreItemConfidence(@NonNull BillTextParserUtil.ParsedBillItem item) {
        if (item.name.length() < 3 || isSuspiciousPrice(item.name, item.price)) {
            return ConfidenceLevel.LOW;
        }
        boolean hasDigitInName = false;
        for (int i = 0; i < item.name.length(); i++) {
            if (Character.isDigit(item.name.charAt(i))) {
                hasDigitInName = true;
                break;
            }
        }
        if (hasDigitInName) return ConfidenceLevel.MEDIUM;
        if (GroceryGroupingHelper.PANTRY_IN_STOCK.equalsIgnoreCase(item.quantity)) {
            return ConfidenceLevel.MEDIUM;
        }
        return ConfidenceLevel.HIGH;
    }

    // #6 Cross photo multi page bill stitching/deduplication
    @NonNull
    public static List<BillTextParserUtil.ParsedBillItem> mergeMultiPhotoBillItems(
            @Nullable List<BillTextParserUtil.ParsedBillItem> first,
            @Nullable List<BillTextParserUtil.ParsedBillItem> second) {
        Map<String, BillTextParserUtil.ParsedBillItem> map = new LinkedHashMap<>();
        appendMerged(map, first);
        appendMerged(map, second);
        return new ArrayList<>(map.values());
    }

    private static void appendMerged(
            Map<String, BillTextParserUtil.ParsedBillItem> target,
            @Nullable List<BillTextParserUtil.ParsedBillItem> list) {
        if (list == null) return;
        for (BillTextParserUtil.ParsedBillItem item : list) {
            if (item == null || item.name.isEmpty()) continue;
            String key = item.name.trim().toLowerCase(Locale.ROOT);
            BillTextParserUtil.ParsedBillItem prev = target.get(key);
            if (prev == null) {
                target.put(key, item);
            } else {
                int count = prev.mergedCount + item.mergedCount;
                String base = prev.quantity.replaceAll("^\\d+x\\s{0,3}", "").trim();
                if (base.isEmpty() || GroceryGroupingHelper.PANTRY_IN_STOCK.equalsIgnoreCase(base)) {
                    base = item.quantity.replaceAll("^\\d+x\\s{0,3}", "").trim();
                }
                String mergedQty = (base.isEmpty() || GroceryGroupingHelper.PANTRY_IN_STOCK.equalsIgnoreCase(base))
                        ? (count + "x") : (count + "x " + base);
                target.put(key, new BillTextParserUtil.ParsedBillItem(
                        prev.name, mergedQty, prev.category,
                        prev.suggestedExpiryDays, prev.nonFood, count,
                        Math.max(prev.price, item.price)));
            }
        }
    }

    // #27 Matching Unpurchased Grocery List Item IDs
    @NonNull
    public static List<GroceryItemEntity> findMatchingUnpurchasedGroceryItems(
            @Nullable List<GroceryItemEntity> groceryList,
            @Nullable List<BillTextParserUtil.ParsedBillItem> addedPantryItems) {
        List<GroceryItemEntity> matches = new ArrayList<>();
        if (groceryList == null || addedPantryItems == null) return matches;
        for (GroceryItemEntity g : groceryList) {
            if (g == null || g.isPurchased() || g.getName() == null) continue;
            String gLow = g.getName().toLowerCase(Locale.ROOT);
            for (BillTextParserUtil.ParsedBillItem p : addedPantryItems) {
                if (p == null || p.name.isEmpty()) continue;
                String pLow = p.name.toLowerCase(Locale.ROOT);
                if (gLow.contains(pLow) || pLow.contains(gLow)) {
                    matches.add(g);
                    break;
                }
            }
        }
        return matches;
    }

    // #18 Persistent Fuzzy Alias Learning
    public static void saveLearnedAlias(
            @NonNull Context context, @NonNull String rawFrom, @NonNull String correctedTo) {
        String key = rawFrom.trim().toLowerCase(Locale.ROOT);
        String val = correctedTo.trim();
        if (key.length() < 2 || val.length() < 2 || key.equalsIgnoreCase(val)) return;
        Map<String, String> all = new LinkedHashMap<>(loadLearnedAliases(context));
        all.put(key, val);
        JSONObject obj = new JSONObject();
        try {
            for (Map.Entry<String, String> e : all.entrySet()) {
                obj.put(e.getKey(), e.getValue());
            }
        } catch (Exception ignored) {
        }
        prefs(context).edit().putString(KEY_LEARNED_ALIASES, obj.toString()).apply();
    }

    @NonNull
    public static Map<String, String> loadLearnedAliases(@NonNull Context context) {
        Map<String, String> out = new LinkedHashMap<>();
        String raw = prefs(context).getString(KEY_LEARNED_ALIASES, "");
        if (raw.isEmpty()) return out;
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                out.put(k, obj.optString(k, k));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    @NonNull
    public static String applyLearnedAliases(@NonNull Map<String, String> aliases, @NonNull String name) {
        String mapped = aliases.get(name.trim().toLowerCase(Locale.ROOT));
        return (mapped != null && !mapped.trim().isEmpty()) ? mapped.trim() : name;
    }

    // #31 Text only scan history (capped at 10, zero photos retained)
    public static final class ScanHistoryEntry {
        public final String dateLabel;
        public final String storeName;
        public final int itemCount;
        public final double grandTotal;

        public ScanHistoryEntry(@NonNull String dateLabel, @NonNull String storeName, int itemCount, double grandTotal) {
            this.dateLabel = dateLabel;
            this.storeName = storeName;
            this.itemCount = itemCount;
            this.grandTotal = grandTotal;
        }
    }

    public static void saveScanHistoryEntry(@NonNull Context context, @NonNull ScanHistoryEntry entry) {
        List<ScanHistoryEntry> list = new ArrayList<>(loadScanHistory(context));
        list.add(0, entry);
        while (list.size() > 10) list.remove(list.size() - 1);
        JSONArray arr = new JSONArray();
        try {
            for (ScanHistoryEntry e : list) {
                JSONObject o = new JSONObject();
                o.put("d", e.dateLabel);
                o.put("s", e.storeName);
                o.put("c", e.itemCount);
                o.put("t", e.grandTotal);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(context).edit().putString(KEY_SCAN_HISTORY, arr.toString()).apply();
    }

    @NonNull
    public static List<ScanHistoryEntry> loadScanHistory(@NonNull Context context) {
        List<ScanHistoryEntry> out = new ArrayList<>();
        String raw = prefs(context).getString(KEY_SCAN_HISTORY, "");
        if (raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new ScanHistoryEntry(
                        o.optString("d", ""),
                        o.optString("s", "Receipt"),
                        o.optInt("c", 0),
                        o.optDouble("t", 0.0)));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // #33 Custom Default Shelf Life Overrides per Category
    public static void saveCategoryShelfLifeDays(
            @NonNull Context context, @NonNull String category, int days) {
        Map<String, Integer> map = new LinkedHashMap<>(loadAllCategoryShelfLifeDays(context));
        map.put(category.trim(), Math.max(0, Math.min(730, days)));
        JSONObject obj = new JSONObject();
        try {
            for (Map.Entry<String, Integer> e : map.entrySet()) {
                obj.put(e.getKey(), e.getValue());
            }
        } catch (Exception ignored) {
        }
        prefs(context).edit().putString(KEY_SHELF_LIFE, obj.toString()).apply();
    }

    @NonNull
    public static Map<String, Integer> loadAllCategoryShelfLifeDays(@NonNull Context context) {
        Map<String, Integer> out = new LinkedHashMap<>();
        String raw = prefs(context).getString(KEY_SHELF_LIFE, "");
        if (raw.isEmpty()) return out;
        try {
            JSONObject obj = new JSONObject(raw);
            Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                out.put(k, obj.optInt(k, 14));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS_RECEIPT_PRO, Context.MODE_PRIVATE);
    }

    private static int parseYear(String raw) {
        int yr = Integer.parseInt(raw);
        return yr < 100 ? (2000 + yr) : yr;
    }

    private static int monthIndex(String abbr) {
        String low = abbr.toLowerCase(Locale.ROOT);
        switch (low.substring(0, Math.min(3, low.length()))) {
            case "jan": return 0;
            case "feb": return 1;
            case "mar": return 2;
            case "apr": return 3;
            case "may": return 4;
            case "jun": return 5;
            case "jul": return 6;
            case "aug": return 7;
            case "sep": return 8;
            case "oct": return 9;
            case "nov": return 10;
            case "dec": return 11;
            default: return -1;
        }
    }

    @Nullable
    private static Long toStartOfDay(int year, int zeroBasedMonth, int day) {
        if (zeroBasedMonth < 0 || zeroBasedMonth > 11 || day < 1 || day > 31) return null;
        Calendar cal = Calendar.getInstance();
        cal.set(year, zeroBasedMonth, day, 0, 0, 0);
        return PantryExpiryUtil.startOfDayMillis(cal.getTimeInMillis());
    }

    private static String trimZero(double v) {
        return Math.abs(v - Math.rint(v)) < 0.005
                ? String.valueOf((long) Math.rint(v))
                : String.format(Locale.ROOT, "%.2f", v);
    }
}
