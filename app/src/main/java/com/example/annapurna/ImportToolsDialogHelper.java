// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.annotation.SuppressLint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Interactive dialogs for Annapurna's power import tools, keeping
 * {@link AddRecipeActivity} focused while wiring offline macro estimation,
 * custom ingredient overrides, optional Open Food Facts lookup, batch link
 * queueing, offline queue management with batch import and per item controls,
 * import history search with real undo actions, local import diagnostics, and
 * opt in assisted WebView extraction.
 */
public final class ImportToolsDialogHelper {

    public interface ImportCallbacks {
        String getIngredientsText();
        String getInstructionsText();
        int getServings();
        String getCurrentUrl();
        void onApplyEstimatedMacros(String kcal, String protein, String carbs, String fats,
                                    String fiber, String sodium, String provenance);
        void onImportUrlRequested(String url);
        default void onRetryQueuedRequested(String url) { onImportUrlRequested(url); }
        void onTranslateAgainRequested();
        void onAssistedHtmlExtracted(String html, String url);
        default void onOpenRecipeRequested(int recipeId) {}
        default void onUndoImportRequested(int recipeId, String title) {}
    }

    private ImportToolsDialogHelper() {
    }

    public static void showToolsMenu(Context context, ImportCallbacks callbacks) {
        int pendingCount = ImportQueueStore.pendingCount(context);
        int failedCount = ImportQueueStore.failedCount(context);
        String queueLabel;
        if (failedCount > 0) {
            queueLabel = context.getString(R.string.import_tools_opt_queue_counts_with_failed,
                    pendingCount, failedCount);
        } else if (pendingCount > 0) {
            queueLabel = context.getString(R.string.import_tools_opt_queue_count, pendingCount);
        } else {
            queueLabel = context.getString(R.string.import_tools_opt_queue);
        }
        String[] options = {
                context.getString(R.string.import_tools_opt_estimate_macros),
                context.getString(R.string.import_tools_opt_off_lookup),
                context.getString(R.string.import_tools_opt_retranslate),
                context.getString(R.string.import_tools_opt_batch_paste),
                queueLabel,
                context.getString(R.string.import_tools_opt_history),
                context.getString(R.string.import_tools_opt_diagnostics),
                context.getString(R.string.import_tools_opt_webview),
                context.getString(R.string.import_tools_opt_domain_rules),
                context.getString(R.string.import_tools_opt_rss_feed),
                context.getString(R.string.import_tools_opt_queue_domains),
                context.getString(R.string.import_tools_opt_bookmarks),
                context.getString(R.string.import_tools_opt_scorecard),
                context.getString(R.string.import_tools_opt_privacy_wifi)
        };
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_title)
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            showOfflineMacroDialog(context, callbacks);
                            break;
                        case 1:
                            showOpenFoodFactsDialog(context);
                            break;
                        case 2:
                            callbacks.onTranslateAgainRequested();
                            break;
                        case 3:
                            showBatchPasteDialog(context);
                            break;
                        case 4:
                            showQueueDialog(context, callbacks);
                            break;
                        case 5:
                            showHistoryDialog(context, callbacks);
                            break;
                        case 6:
                            showDiagnosticsDialog(context);
                            break;
                        case 7:
                            showAssistedWebViewDialog(context, callbacks);
                            break;
                        case 8:
                            showDomainCleanupRuleDialog(context, callbacks);
                            break;
                        case 9:
                            showRssFeedImportDialog(context);
                            break;
                        case 10:
                            showQueueDomainSummaryDialog(context);
                            break;
                        case 11:
                    showBookmarksImportDialog(context);
                    break;
                case 12:
                    showDomainScorecardDialog(context);
                    break;
                case 13:
                    showPrivacyAndWifiDialog(context);
                    break;
                default:
                            break;
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Interactive per ingredient macro estimate with toggleable rows and confidence summary. */
    public static void showOfflineMacroDialog(Context context, ImportCallbacks callbacks) {
        String ingredients = callbacks.getIngredientsText();
        if (ingredients == null || ingredients.trim().isEmpty()) {
            Toast.makeText(context, R.string.import_tools_add_ingredients_first, Toast.LENGTH_SHORT).show();
            return;
        }
        Map<String, CustomIngredientStore.CustomMacroEntry> custom =
                CustomIngredientStore.asLookupMap(context);
        OfflineMacroEstimator.MacroEstimate estimate = OfflineMacroEstimator.estimate(
                ingredients, callbacks.getInstructionsText(), callbacks.getServings(), custom);
        List<OfflineMacroEstimator.IngredientRow> rows = estimate.rows;
        if (rows.isEmpty()) {
            Toast.makeText(context, R.string.import_tools_no_countable_ingredients, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[rows.size()];
        boolean[] checked = new boolean[rows.size()];
        String zeroCal = context.getString(R.string.import_tools_zero_cal);
        String unmatched = context.getString(R.string.import_tools_unmatched);
        for (int i = 0; i < rows.size(); i++) {
            OfflineMacroEstimator.IngredientRow row = rows.get(i);
            checked[i] = row.includedInMacros;
            String status = row.negligible ? zeroCal
                    : (row.matched ? Math.round(row.calories) + " kcal" : unmatched);
            labels[i] = row.cleanedName + " (" + status + ")";
        }

        new MaterialAlertDialogBuilder(context)
                .setTitle(estimate.confidenceSummary(context))
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> {
                    checked[which] = isChecked;
                    rows.get(which).includedInMacros = isChecked;
                })
                .setPositiveButton(R.string.import_tools_apply_per_serving, (d, w) -> {
                    double cal = 0, pro = 0, carb = 0, fat = 0, fiber = 0, sodium = 0;
                    for (OfflineMacroEstimator.IngredientRow row : rows) {
                        if (row.includedInMacros && row.matched) {
                            cal += row.calories;
                            pro += row.protein;
                            carb += row.carbs;
                            fat += row.fats;
                            fiber += row.fiber;
                            sodium += row.sodiumMg;
                        }
                    }
                    int s = Math.max(1, estimate.servings);
                    callbacks.onApplyEstimatedMacros(
                            VideoSignalExtractor.formatClean(cal / s),
                            VideoSignalExtractor.formatClean(pro / s),
                            VideoSignalExtractor.formatClean(carb / s),
                            VideoSignalExtractor.formatClean(fat / s),
                            VideoSignalExtractor.formatClean(fiber / s),
                            VideoSignalExtractor.formatClean(sodium / s),
                            "offline_estimate"
                    );
                    Toast.makeText(context, R.string.import_tools_macros_applied, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showOpenFoodFactsDialog(Context context) {
        EditText input = new EditText(context);
        input.setHint(R.string.import_tools_off_hint);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_off_title)
                .setMessage(R.string.import_tools_off_message)
                .setView(input)
                .setPositiveButton(R.string.import_tools_off_search, (d, w) -> {
                    String query = input.getText() != null ? input.getText().toString().trim() : "";
                    if (query.isEmpty()) return;
                    AnnapurnaApp app = (AnnapurnaApp) context.getApplicationContext();
                    app.getDiskIOExecutor().execute(() -> {
                        List<OpenFoodFactsLookupHelper.ProductMacro> results =
                                OpenFoodFactsLookupHelper.searchProducts(query, null);
                        Handler main = new Handler(Looper.getMainLooper());
                        main.post(() -> {
                            if (results.isEmpty()) {
                                Toast.makeText(context, R.string.import_tools_off_none, Toast.LENGTH_SHORT).show();
                                return;
                            }
                            String[] items = new String[results.size()];
                            for (int i = 0; i < results.size(); i++) {
                                OpenFoodFactsLookupHelper.ProductMacro p = results.get(i);
                                items[i] = p.productName + " (" + Math.round(p.caloriesPer100g)
                                        + " kcal, " + Math.round(p.proteinPer100g) + "g P / 100g)";
                            }
                            new MaterialAlertDialogBuilder(context)
                                    .setTitle(R.string.import_tools_off_save_title)
                                    .setItems(items, (dlg, idx) -> {
                                        CustomIngredientStore.save(context, results.get(idx).toCustomEntry());
                                        Toast.makeText(context, R.string.import_tools_off_saved, Toast.LENGTH_SHORT).show();
                                    })
                                    .setNegativeButton(android.R.string.cancel, null)
                                    .show();
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showBatchPasteDialog(Context context) {
        EditText input = new EditText(context);
        input.setHint(R.string.import_tools_batch_hint);
        input.setMinLines(3);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_batch_title)
                .setView(input)
                .setPositiveButton(R.string.import_tools_batch_queue_btn, (d, w) -> {
                    String text = input.getText() != null ? input.getText().toString() : "";
                    List<String> urls = LinkParserUtil.extractAllUrls(text);
                    int added = 0;
                    for (String url : urls) {
                        if (ImportQueueStore.enqueue(context, url)) added++;
                    }
                    Toast.makeText(context,
                            context.getString(R.string.import_tools_batch_queued_toast, added, urls.size()),
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showQueueDialog(Context context, ImportCallbacks callbacks) {
        List<ImportQueueStore.QueuedItem> items = ImportQueueStore.queuedItems(context);
        if (items.isEmpty()) {
            Toast.makeText(context, R.string.import_tools_queue_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            ImportQueueStore.QueuedItem item = items.get(i);
            String reason = item.lastFailureReason.isEmpty() ? "" : item.lastFailureReason;
            ImportQueueStore.State state = ImportQueueStore.stateOf(item);
            String status;
            if (state == ImportQueueStore.State.RETRYING) {
                status = context.getString(R.string.import_tools_queue_status_retrying);
            } else if (state == ImportQueueStore.State.FAILED) {
                status = context.getString(
                        R.string.import_tools_queue_status_failed, item.retryCount, reason);
            } else {
                status = context.getString(R.string.import_tools_queue_status_waiting);
            }
            labels[i] = item.url + "\n" + status;
        }
        boolean hasFailed = ImportQueueStore.failedCount(context) > 0;
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.import_tools_queue_title, items.size()))
                .setItems(labels, (d, idx) -> showQueueItemActions(context, items.get(idx), callbacks))
                .setPositiveButton(R.string.import_tools_queue_import_all, (d, w) -> {
                    AnnapurnaApp app = (AnnapurnaApp) context.getApplicationContext();
                    Handler main = new Handler(Looper.getMainLooper());
                    Toast.makeText(context, R.string.queue_retrying_toast, Toast.LENGTH_SHORT).show();
                    app.getDiskIOExecutor().execute(() -> {
                        AnnapurnaApp.QueueBatchResult res = app.drainOfflineQueueNow();
                        main.post(() -> Toast.makeText(context,
                                context.getString(R.string.import_tools_queue_batch_done,
                                        res.imported, res.skippedDuplicates, res.failed),
                                Toast.LENGTH_LONG).show());
                    });
                })
                .setNegativeButton(android.R.string.cancel, null);
        if (hasFailed) {
            builder.setNeutralButton(R.string.import_tools_queue_clear_failed, (d, w) -> {
                int removed = ImportQueueStore.clearFailed(context);
                Toast.makeText(context,
                        context.getResources().getQuantityString(
                                R.plurals.import_tools_queue_failed_cleared_plurals, removed, removed),
                        Toast.LENGTH_SHORT).show();
            });
        } else {
            builder.setNeutralButton(R.string.import_tools_queue_clear_all, (d, w) -> {
                ImportQueueStore.clear(context);
                Toast.makeText(context, R.string.import_tools_queue_cleared, Toast.LENGTH_SHORT).show();
            });
        }
        builder.show();
    }

    private static void showQueueItemActions(Context context,
                                             ImportQueueStore.QueuedItem item,
                                             ImportCallbacks callbacks) {
        String[] actions = {
                context.getString(R.string.import_tools_queue_retry_now),
                context.getString(R.string.import_tools_queue_copy_url),
                context.getString(R.string.import_tools_queue_remove)
        };
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_queue_item_title)
                .setItems(actions, (d, which) -> {
                    if (which == 0) {
                        callbacks.onRetryQueuedRequested(item.url);
                    } else if (which == 1) {
                        ClipboardManager cm = (ClipboardManager)
                                context.getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("recipe_url", item.url));
                            Toast.makeText(context, R.string.import_tools_queue_copied,
                                    Toast.LENGTH_SHORT).show();
                        }
                    } else if (which == 2) {
                        ImportQueueStore.remove(context, item.url);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showHistoryDialog(Context context, ImportCallbacks callbacks) {
        EditText queryInput = new EditText(context);
        queryInput.setHint(R.string.import_tools_history_search_hint);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_history_search_title)
                .setView(queryInput)
                .setPositiveButton(R.string.import_tools_history_show, (d, w) -> {
                    String q = queryInput.getText() != null ? queryInput.getText().toString() : "";
                    List<ImportHistoryStore.Entry> entries = ImportHistoryStore.search(context, q, "");
                    if (entries.isEmpty()) {
                        Toast.makeText(context, R.string.import_tools_history_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String[] labels = new String[entries.size()];
                    for (int i = 0; i < entries.size(); i++) {
                        ImportHistoryStore.Entry e = entries.get(i);
                        labels[i] = (e.title.isEmpty() ? e.url : e.title) + " [" + e.source + "]";
                    }
                    new MaterialAlertDialogBuilder(context)
                            .setTitle(context.getString(R.string.import_tools_history_title, entries.size()))
                            .setItems(labels, (dlg, idx) -> showHistoryEntryActions(context, entries.get(idx), callbacks))
                            .setNeutralButton(R.string.import_tools_history_clear_all, (dlg, which) -> {
                                ImportHistoryStore.clear(context);
                                Toast.makeText(context, R.string.import_tools_history_cleared, Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton(android.R.string.ok, null)
                            .show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showHistoryEntryActions(Context context,
                                                ImportHistoryStore.Entry entry,
                                                ImportCallbacks callbacks) {
        String[] actions = {
                context.getString(R.string.import_tools_history_action_open),
                context.getString(R.string.import_tools_history_action_reimport),
                context.getString(R.string.import_tools_history_action_undo)
        };
        String title = entry.title.isEmpty() ? entry.url : entry.title;
        new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setItems(actions, (d, which) -> {
                    if (which == 0) {
                        callbacks.onOpenRecipeRequested(entry.recipeId);
                    } else if (which == 1) {
                        callbacks.onImportUrlRequested(entry.url);
                    } else if (which == 2) {
                        callbacks.onUndoImportRequested(entry.recipeId, title);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showDiagnosticsDialog(Context context) {
        List<ImportDiagnosticsStore.DiagnosticEntry> entries = ImportDiagnosticsStore.list(context);
        if (entries.isEmpty()) {
            Toast.makeText(context, R.string.import_tools_diag_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder sb = new StringBuilder();
        DateFormat df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault());
        for (ImportDiagnosticsStore.DiagnosticEntry e : entries) {
            sb.append(df.format(new Date(e.timestampMillis)))
                    .append("\nHost: ").append(e.host)
                    .append("\nStatus: ").append(e.statusCode)
                    .append(" | Branch: ").append(e.parserBranch)
                    .append("\nCharset: ").append(e.charset.isEmpty() ? "n/a" : e.charset)
                    .append(" | Time: ").append(e.elapsedMs).append(" ms")
                    .append("\nNote: ").append(e.note)
                    .append("\n\n");
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_diag_title)
                .setMessage(sb.toString().trim())
                .setNeutralButton(R.string.import_tools_diag_clear, (d, w) -> ImportDiagnosticsStore.clear(context))
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private static void showAssistedWebViewDialog(Context context, ImportCallbacks callbacks) {
        String url = callbacks.getCurrentUrl();
        if (url == null || !ImportNetworkUtil.isAllowedRemoteUrl(url)) {
            Toast.makeText(context, R.string.import_tools_webview_invalid_url, Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        WebView webView = new WebView(context);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setDomStorageEnabled(true);
        webView.getSettings().setAllowFileAccess(false);
        webView.getSettings().setAllowContentAccess(false);
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            webView.getSettings().setAllowFileAccessFromFileURLs(false);
            webView.getSettings().setAllowUniversalAccessFromFileURLs(false);
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            webView.getSettings().setSafeBrowsingEnabled(true);
        }
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String target = request != null && request.getUrl() != null ? request.getUrl().toString() : "";
                return !ImportNetworkUtil.isAllowedRemoteUrl(target);
            }
        });
        webView.loadUrl(url);
        container.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 900));

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_webview_title)
                .setMessage(R.string.import_tools_webview_message)
                .setView(container)
                .setPositiveButton(R.string.import_tools_webview_extract, (d, w) ->
                        webView.evaluateJavascript("document.documentElement.outerHTML", value -> {
                            webView.destroy();
                            if (value != null && value.length() > 10) {
                                String html = decodeJsString(value);
                                callbacks.onAssistedHtmlExtracted(html, url);
                            }
                        }))
                .setNegativeButton(android.R.string.cancel, (d, w) -> webView.destroy())
                .setOnCancelListener(d -> webView.destroy())
                .show();
    }

    private static void showDomainCleanupRuleDialog(Context context, ImportCallbacks callbacks) {
        String currentUrl = callbacks.getCurrentUrl();
        String domain = LinkImportEnhancerUtil.normalizeDomainKey(currentUrl);
        if (domain.isEmpty()) {
            domain = "example.com";
        }
        final String targetDomain = domain;
        EditText input = new EditText(context);
        input.setHint(R.string.import_tools_domain_rules_hint);
        input.setText(LinkImportEnhancerUtil.loadDomainCleanupPhrase(context, targetDomain));
        int pad = Math.round(UiPolishHelper.dpToPx(context, 16));
        LinearLayout box = new LinearLayout(context);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.import_tools_domain_rules_title) + " (" + targetDomain + ")")
                .setView(box)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    LinkImportEnhancerUtil.saveDomainCleanupPhrase(
                            context, targetDomain, input.getText().toString());
                    Toast.makeText(context, R.string.import_tools_domain_rules_saved, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showRssFeedImportDialog(Context context) {
        EditText input = new EditText(context);
        input.setMinLines(4);
        int pad = Math.round(UiPolishHelper.dpToPx(context, 16));
        LinearLayout box = new LinearLayout(context);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_rss_title)
                .setView(box)
                .setPositiveButton(R.string.action_add, (d, w) -> {
                    List<ReimportDiffAndHealthUtil.FeedEntry> entries =
                            ReimportDiffAndHealthUtil.parseRssOrAtomFeed(input.getText().toString());
                    if (entries.isEmpty()) {
                        Toast.makeText(context, R.string.import_tools_rss_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int added = 0;
                    for (ReimportDiffAndHealthUtil.FeedEntry entry : entries) {
                        if (ImportQueueStore.enqueue(context, entry.url)) {
                            added++;
                        }
                    }
                    Toast.makeText(context,
                            context.getString(R.string.import_tools_rss_queued, added),
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showQueueDomainSummaryDialog(Context context) {
        List<String> urls = ImportQueueStore.queuedUrls(context);
        String summary = ImportCacheAndRateLimitStore.formatQueueDomainSummary(urls);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_queue_domains_title)
                .setMessage(summary.isEmpty()
                        ? context.getString(R.string.import_tools_queue_empty)
                        : summary)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static void showBookmarksImportDialog(Context context) {
        EditText input = new EditText(context);
        input.setMinLines(4);
        int pad = Math.round(UiPolishHelper.dpToPx(context, 16));
        LinearLayout box = new LinearLayout(context);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_bookmarks_title)
                .setView(box)
                .setPositiveButton(R.string.action_add, (d, w) -> {
                    List<LinkWrapperAndSanitizerUtil.DiscoveredLink> links =
                            LinkWrapperAndSanitizerUtil.parseBookmarksHtml(input.getText().toString());
                    if (links.isEmpty()) {
                        Toast.makeText(context, R.string.import_tools_bookmarks_empty, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    int added = 0;
                    for (LinkWrapperAndSanitizerUtil.DiscoveredLink link : links) {
                        if (ImportQueueStore.enqueue(context, link.url)) {
                            added++;
                        }
                    }
                    Toast.makeText(context,
                            context.getString(R.string.import_tools_bookmarks_queued, added),
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showDomainScorecardDialog(Context context) {
        String card = ImportPrivacyAndReliabilityUtil.formatDomainReliabilityScorecard(context);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_scorecard_title)
                .setMessage(card.isEmpty()
                        ? context.getString(R.string.import_tools_scorecard_empty)
                        : card)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static void showPrivacyAndWifiDialog(Context context) {
        String[] labels = {
                context.getString(R.string.import_tools_privacy_strict),
                context.getString(R.string.import_tools_privacy_wifi_only),
                context.getString(R.string.import_tools_privacy_clipboard_pill)
        };
        boolean[] checked = {
                ImportPrivacyAndReliabilityUtil.isStrictPrivacyMode(context),
                ImportPrivacyAndReliabilityUtil.isWifiOnlyQueueEnabled(context),
                ImportPrivacyAndReliabilityUtil.isClipboardPromptEnabled(context)
        };
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.import_tools_opt_privacy_wifi)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.action_save, (d, w) -> {
                    ImportPrivacyAndReliabilityUtil.setStrictPrivacyMode(context, checked[0]);
                    ImportPrivacyAndReliabilityUtil.setWifiOnlyQueueEnabled(context, checked[1]);
                    ImportPrivacyAndReliabilityUtil.setClipboardPromptEnabled(context, checked[2]);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static String decodeJsString(String raw) {
        try {
            org.json.JSONArray arr = new org.json.JSONArray("[" + raw + "]");
            return arr.optString(0, "");
        } catch (Exception e) {
            return raw;
        }
    }
}
