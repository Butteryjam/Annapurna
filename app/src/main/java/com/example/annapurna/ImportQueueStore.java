package com.example.annapurna;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Persists pasted/shared recipe links queued for offline or retry import,
 * tracking timestamps, retry counts, failure reason, and Retry-After delay
 * with canonical URL deduplication.
 */
public final class ImportQueueStore {
    private static final String TAG = "ImportQueueStore";
    static final int MAX_QUEUED = 50;
    private static final String PREFS = "import_queue";
    private static final String KEY_URLS = "queued_urls";
    private static final String KEY_ITEMS = "queued_items_v2";

    public static final class QueuedItem {
        public final String url;
        public final long queuedAtMillis;
        public final int retryCount;
        public final String lastFailureReason;
        public final long nextRetryAfterMillis;

        public QueuedItem(String url, long queuedAtMillis, int retryCount,
                          String lastFailureReason, long nextRetryAfterMillis) {
            this.url = url != null ? url : "";
            this.queuedAtMillis = queuedAtMillis;
            this.retryCount = Math.max(0, retryCount);
            this.lastFailureReason = lastFailureReason != null ? lastFailureReason : "";
            this.nextRetryAfterMillis = Math.max(0L, nextRetryAfterMillis);
        }
    }

    public enum State { WAITING, RETRYING, FAILED }

    // In memory only: a retry does not outlive the process that runs it.
    private static final Set<String> RETRYING = new HashSet<>();

    private ImportQueueStore() {}

    /** Claims a link for one import attempt; false when an attempt is already running. */
    public static synchronized boolean beginRetry(String url) {
        return url != null && RETRYING.add(retryKey(url));
    }

    /** Releases a link without changing its queue entry. */
    public static synchronized void endRetry(String url) {
        if (url != null) RETRYING.remove(retryKey(url));
    }

    /** Records why an attempt failed and releases the link. */
    public static synchronized void failRetry(Context context, String url,
                                              String reason, long retryAfterDelayMs) {
        recordFailure(context, url, reason, retryAfterDelayMs);
        endRetry(url);
    }

    public static synchronized State stateOf(QueuedItem item) {
        if (RETRYING.contains(retryKey(item.url))) return State.RETRYING;
        if (item.retryCount > 0 || !item.lastFailureReason.isEmpty()) return State.FAILED;
        return State.WAITING;
    }

    private static String retryKey(String url) {
        return canonicalizeForDedup(url).toLowerCase(Locale.ROOT);
    }

    public static boolean isOnline(Context context) {
        if (context == null) return false;
        ConnectivityManager cm = (ConnectivityManager)
                context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network network = cm.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** Returns true when the canonical link was newly queued. */
    public static synchronized boolean enqueue(Context context, String url) {
        if (context == null || url == null || url.trim().isEmpty()) return false;
        String clean = canonicalizeForDedup(url);
        List<QueuedItem> items = loadItems(context);
        for (QueuedItem existing : items) {
            if (canonicalizeForDedup(existing.url).equalsIgnoreCase(clean)) {
                return false;
            }
        }
        if (items.size() >= MAX_QUEUED) return false;
        items.add(new QueuedItem(url.trim(), System.currentTimeMillis(), 0, "", 0L));
        saveItems(context, items);
        return true;
    }

    public static synchronized List<String> queuedUrls(Context context) {
        List<String> out = new ArrayList<>();
        if (context == null) return out;
        for (QueuedItem item : loadItems(context)) {
            out.add(item.url);
        }
        return out;
    }

    public static synchronized List<QueuedItem> queuedItems(Context context) {
        return context == null ? new ArrayList<>() : loadItems(context);
    }

    /** Removes and returns the oldest queued link, or empty string. */
    public static synchronized String poll(Context context) {
        if (context == null) return "";
        List<QueuedItem> items = loadItems(context);
        if (items.isEmpty()) return "";
        QueuedItem first = items.remove(0);
        saveItems(context, items);
        return first.url;
    }

    public static synchronized void remove(Context context, String url) {
        if (context == null || url == null) return;
        String target = canonicalizeForDedup(url);
        List<QueuedItem> items = loadItems(context);
        items.removeIf(item -> canonicalizeForDedup(item.url).equalsIgnoreCase(target));
        saveItems(context, items);
        endRetry(url);
    }

    public static synchronized void recordFailure(Context context, String url,
                                                 String reason, long retryAfterDelayMs) {
        if (context == null || url == null) return;
        String target = canonicalizeForDedup(url);
        List<QueuedItem> items = loadItems(context);
        long now = System.currentTimeMillis();
        for (int i = 0; i < items.size(); i++) {
            QueuedItem item = items.get(i);
            if (canonicalizeForDedup(item.url).equalsIgnoreCase(target)) {
                long nextRetry = retryAfterDelayMs > 0 ? now + retryAfterDelayMs : now;
                items.set(i, new QueuedItem(item.url, item.queuedAtMillis,
                        item.retryCount + 1, reason, nextRetry));
                break;
            }
        }
        saveItems(context, items);
    }

    public static synchronized void clear(Context context) {
        if (context == null) return;
        prefs(context).edit().remove(KEY_ITEMS).remove(KEY_URLS).apply();
        RETRYING.clear();
    }

    public static synchronized int size(Context context) {
        return context == null ? 0 : loadItems(context).size();
    }

    public static final int MAX_AUTO_RETRIES = 3;

    /** Count of queued items still eligible for automatic retry. */
    public static synchronized int pendingCount(Context context) {
        if (context == null) return 0;
        int count = 0;
        for (QueuedItem item : loadItems(context)) {
            if (item.retryCount < MAX_AUTO_RETRIES) count++;
        }
        return count;
    }

    /** Count of queued items that have exhausted automatic retries. */
    public static synchronized int failedCount(Context context) {
        if (context == null) return 0;
        int count = 0;
        for (QueuedItem item : loadItems(context)) {
            if (item.retryCount >= MAX_AUTO_RETRIES) count++;
        }
        return count;
    }

    /** Removes only permanently failed items, returning how many were deleted. */
    public static synchronized int clearFailed(Context context) {
        if (context == null) return 0;
        List<QueuedItem> items = loadItems(context);
        int before = items.size();
        items.removeIf(item -> item.retryCount >= MAX_AUTO_RETRIES);
        saveItems(context, items);
        return before - items.size();
    }

    /** Resets retry count and delay so a failed link can be retried immediately. */
    public static synchronized void resetRetry(Context context, String url) {
        if (context == null || url == null) return;
        String target = canonicalizeForDedup(url);
        List<QueuedItem> items = loadItems(context);
        for (int i = 0; i < items.size(); i++) {
            QueuedItem item = items.get(i);
            if (canonicalizeForDedup(item.url).equalsIgnoreCase(target)) {
                items.set(i, new QueuedItem(item.url, item.queuedAtMillis, 0, "", 0L));
                break;
            }
        }
        saveItems(context, items);
    }

    private static String canonicalizeForDedup(String raw) {
        String key = LinkParserUtil.duplicateImportKey(raw);
        return key.isEmpty() ? raw.trim() : key;
    }

    static List<QueuedItem> loadItems(Context context) {
        List<QueuedItem> out = new ArrayList<>();
        SharedPreferences p = prefs(context);
        String rawV2 = p.getString(KEY_ITEMS, null);
        if (rawV2 != null && !rawV2.trim().isEmpty()) {
            try {
                JSONArray arr = new JSONArray(rawV2);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.optJSONObject(i);
                    if (obj == null) continue;
                    String url = obj.optString("url", "").trim();
                    if (url.isEmpty()) continue;
                    String key = canonicalizeForDedup(url);
                    boolean dup = false;
                    for (QueuedItem existing : out) {
                        if (canonicalizeForDedup(existing.url).equalsIgnoreCase(key)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) {
                        out.add(new QueuedItem(
                                url,
                                obj.optLong("queuedAt", 0L),
                                obj.optInt("retries", 0),
                                obj.optString("reason", ""),
                                obj.optLong("nextRetryAt", 0L)
                        ));
                    }
                }
                return out;
            } catch (Exception e) {
                AppLog.warn(TAG, "Corrupt v2 queue JSON; backing up and resetting", e);
                p.edit().putString("queued_items_corrupt_backup", rawV2).apply();
                return new ArrayList<>();
            }
        }
        // Legacy v1 string array migration
        String legacy = p.getString(KEY_URLS, "[]");
        try {
            JSONArray arr = new JSONArray(legacy == null ? "[]" : legacy);
            for (int i = 0; i < arr.length(); i++) {
                String v = arr.optString(i, "").trim();
                if (!v.isEmpty()) {
                    out.add(new QueuedItem(v, 0L, 0, "", 0L));
                }
            }
        } catch (Exception e) {
            AppLog.warn(TAG, "Corrupt legacy queue JSON; backing up", e);
            p.edit().putString("queued_urls_corrupt_backup", legacy).apply();
        }
        return out;
    }

    private static void saveItems(Context context, List<QueuedItem> items) {
        JSONArray v2 = new JSONArray();
        JSONArray legacy = new JSONArray();
        for (QueuedItem item : items) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("url", item.url);
                obj.put("queuedAt", item.queuedAtMillis);
                obj.put("retries", item.retryCount);
                obj.put("reason", item.lastFailureReason);
                obj.put("nextRetryAt", item.nextRetryAfterMillis);
                v2.put(obj);
                legacy.put(item.url);
            } catch (JSONException ignored) {
            }
        }
        prefs(context).edit()
                .putString(KEY_ITEMS, v2.toString())
                .putString(KEY_URLS, legacy.toString())
                .apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
