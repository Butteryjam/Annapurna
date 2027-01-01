// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Rich interactive "What can I cook?" / "Cook with what is left" dialog helper.
 * Wires freeform leftover input, voice dictation, paste, recent combos, fridge
 * leftover shelf, must use pins, smart swaps, custom synonyms, missing count
 * buckets, meal slot and time filters, sorting, rich RecyclerView cards without
 * a 15 item cap, match audit, duplicate safe selective grocery additions,
 * scaled cooking launch, meal planner slotting, leftover logging, combo pairs,
 * and unlock recovery hints.
 */
public final class PantrySuggestionsDialogHelper {

    public interface HostCallbacks {
        void openRecipe(int recipeId, int initialServings);
        void launchVoiceInput(VoiceResultListener listener);
    }

    public interface VoiceResultListener {
        void onSpokenText(String spokenText);
    }

    private static final class DialogState {
        final List<RecipeEntity> recipes;
        final List<PantryItemEntity> pantry;
        final PantryMatchIntelligenceUtil.MatchOptions options = new PantryMatchIntelligenceUtil.MatchOptions();
        String freeformText = "";
        boolean includeFridgeLeftovers = true;
        List<PantryMatchIntelligenceUtil.RichRecipeMatch> lastMatches = Collections.emptyList();
        List<PantryMatchIntelligenceUtil.RichRecipeMatch> allUnbucketedMatches = Collections.emptyList();

        DialogState(List<RecipeEntity> recipes, List<PantryItemEntity> pantry, Context ctx) {
            this.recipes = recipes != null ? recipes : Collections.emptyList();
            this.pantry = pantry != null ? pantry : Collections.emptyList();
            this.options.customSynonyms.putAll(PantryMatchIntelligenceUtil.loadCustomSynonyms(ctx));
        }
    }

    private PantrySuggestionsDialogHelper() {
    }

    public static void show(
            @NonNull Activity activity,
            @NonNull AppDatabase db,
            @NonNull Executor diskExecutor,
            @NonNull HostCallbacks callbacks
    ) {
        diskExecutor.execute(() -> {
            List<PantryItemEntity> pantry = db.pantryDao().getAvailablePantryItemsList();
            List<RecipeEntity> recipes = db.recipeDao().getAllRecipesList();
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (recipes.isEmpty()) {
                    Toast.makeText(activity, R.string.pantry_match_none_found, Toast.LENGTH_SHORT).show();
                    return;
                }
                showDialogInternal(activity, db, diskExecutor, callbacks,
                        new DialogState(recipes, pantry, activity));
            });
        });
    }

    private static void showDialogInternal(
            Activity activity,
            AppDatabase db,
            Executor diskExecutor,
            HostCallbacks callbacks,
            DialogState state
    ) {
        float d = activity.getResources().getDisplayMetrics().density;
        int pad = Math.round(12 * d);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Math.round(8 * d), pad, Math.round(4 * d));

        // 1. Full width freeform leftover input bar so hint never clips.
        EditText freeformInput = new EditText(activity);
        freeformInput.setHint(R.string.pantry_pro_hint_leftovers);
        freeformInput.setSingleLine(true);
        freeformInput.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(freeformInput);

        // 2. Recent ad hoc searches row.
        HorizontalScrollView recentScroll = new HorizontalScrollView(activity);
        recentScroll.setHorizontalScrollBarEnabled(false);
        ChipGroup recentGroup = new ChipGroup(activity);
        recentGroup.setSingleLine(true);
        recentScroll.addView(recentGroup);
        root.addView(recentScroll);

        // 3. Tools row: Speak, Paste, Include fridge leftovers, Smart swaps, Pin must use, Synonyms.
        HorizontalScrollView toolsScroll = new HorizontalScrollView(activity);
        toolsScroll.setHorizontalScrollBarEnabled(false);
        ChipGroup toolsGroup = new ChipGroup(activity);
        toolsGroup.setSingleLine(true);

        Chip chipSpeak = new Chip(activity);
        chipSpeak.setText(R.string.pantry_pro_voice_btn);
        Chip chipPaste = new Chip(activity);
        chipPaste.setText(R.string.pantry_pro_paste_btn);
        Chip chipFridge = makeToggleChip(activity, activity.getString(R.string.pantry_pro_use_fridge), true);
        Chip chipSwaps = makeToggleChip(activity, activity.getString(R.string.pantry_pro_allow_swaps), false);
        Chip chipPin = new Chip(activity);
        chipPin.setText(R.string.pantry_pro_pin_btn);
        Chip chipSyn = new Chip(activity);
        chipSyn.setText(R.string.pantry_pro_synonyms_btn);

        toolsGroup.addView(chipSpeak);
        toolsGroup.addView(chipPaste);
        toolsGroup.addView(chipFridge);
        toolsGroup.addView(chipSwaps);
        toolsGroup.addView(chipPin);
        toolsGroup.addView(chipSyn);
        toolsScroll.addView(toolsGroup);
        root.addView(toolsScroll);

        // 4. Missing count buckets row.
        HorizontalScrollView bucketScroll = new HorizontalScrollView(activity);
        bucketScroll.setHorizontalScrollBarEnabled(false);
        ChipGroup bucketGroup = new ChipGroup(activity);
        bucketGroup.setSingleSelection(true);
        bucketGroup.setSelectionRequired(true);
        bucketGroup.setSingleLine(true);
        Chip bAll = makeToggleChip(activity, activity.getString(R.string.pantry_pro_bucket_all), true);
        Chip bReady = makeToggleChip(activity, activity.getString(R.string.pantry_pro_bucket_ready), false);
        Chip bM1 = makeToggleChip(activity, activity.getString(R.string.pantry_pro_bucket_m1), false);
        Chip bM2 = makeToggleChip(activity, activity.getString(R.string.pantry_pro_bucket_m2), false);
        Chip bM3 = makeToggleChip(activity, activity.getString(R.string.pantry_pro_bucket_m3), false);
        bucketGroup.addView(bAll);
        bucketGroup.addView(bReady);
        bucketGroup.addView(bM1);
        bucketGroup.addView(bM2);
        bucketGroup.addView(bM3);
        bucketScroll.addView(bucketGroup);
        root.addView(bucketScroll);

        // 5. Category filter + prep time cap + sort row.
        HorizontalScrollView filterScroll = new HorizontalScrollView(activity);
        filterScroll.setHorizontalScrollBarEnabled(false);
        ChipGroup filterGroup = new ChipGroup(activity);
        filterGroup.setSingleLine(true);

        MaterialButton btnSort = makeCompactOutlinedBtn(activity, R.string.pantry_pro_sort_best, d);
        MaterialButton btnTime = makeCompactOutlinedBtn(activity, R.string.pantry_pro_time_any, d);
        MaterialButton btnCat = makeCompactOutlinedBtn(activity, R.string.pantry_pro_bucket_all, d);
        filterGroup.addView(btnSort);
        filterGroup.addView(btnTime);
        filterGroup.addView(btnCat);
        filterScroll.addView(filterGroup);
        root.addView(filterScroll);

        // 6. Count + zero results recovery + leftover combo strip.
        TextView txtSummary = new TextView(activity);
        txtSummary.setTextSize(13f);
        txtSummary.setTypeface(txtSummary.getTypeface(), Typeface.BOLD);
        txtSummary.setPadding(0, Math.round(6 * d), 0, Math.round(4 * d));
        root.addView(txtSummary);

        TextView txtRecovery = new TextView(activity);
        txtRecovery.setTextSize(12f);
        txtRecovery.setVisibility(View.GONE);
        txtRecovery.setPadding(0, 0, 0, Math.round(4 * d));
        txtRecovery.setTextColor(MaterialColors.getColor(
                txtRecovery, androidx.appcompat.R.attr.colorPrimary));
        root.addView(txtRecovery);

        TextView txtCombo = new TextView(activity);
        txtCombo.setTextSize(12f);
        txtCombo.setVisibility(View.GONE);
        txtCombo.setPadding(0, 0, 0, Math.round(6 * d));
        root.addView(txtCombo);

        // 7. Rich RecyclerView list (no hardcoded 15 item cap).
        RecyclerView recyclerView = new RecyclerView(activity);
        recyclerView.setLayoutManager(new LinearLayoutManager(activity));
        int listHeight = Math.round(340 * d);
        recyclerView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, listHeight));

        final Runnable[] refreshRef = new Runnable[1];
        MatchCardAdapter adapter = new MatchCardAdapter(activity, d,
                match -> showMatchAuditDialog(activity, db, diskExecutor, callbacks, state, match, refreshRef[0]),
                match -> {
                    int targetServings = match.maxServableServings > 0
                            ? match.maxServableServings
                            : match.recipe.getServings();
                    callbacks.openRecipe(match.recipe.getId(), targetServings);
                },
                match -> showAddToMealPlanPicker(activity, db, diskExecutor, match.recipe),
                match -> logCookedLeftover(activity, match.recipe)
        );
        recyclerView.setAdapter(adapter);
        root.addView(recyclerView);

        // Build recent chips helper.
        Runnable rebuildRecent = () -> {
            recentGroup.removeAllViews();
            List<String> recents = PantryMatchIntelligenceUtil.loadRecentCombos(activity);
            if (recents.isEmpty()) {
                recentScroll.setVisibility(View.GONE);
                return;
            }
            recentScroll.setVisibility(View.VISIBLE);
            TextView lbl = new TextView(activity);
            lbl.setText(R.string.pantry_pro_recent_label);
            lbl.setTextSize(12f);
            lbl.setPadding(0, 0, Math.round(4 * d), 0);
            lbl.setGravity(Gravity.CENTER_VERTICAL);
            recentGroup.addView(lbl);
            for (String combo : recents) {
                Chip c = new Chip(activity);
                c.setText(combo);
                c.setOnClickListener(v -> freeformInput.setText(combo));
                recentGroup.addView(c);
            }
        };
        rebuildRecent.run();

        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final AtomicInteger generation = new AtomicInteger(0);
        final Runnable[] debouncedRef = new Runnable[1];

        refreshRef[0] = () -> {
            final int gen = generation.incrementAndGet();
            final String textSnapshot = state.freeformText;
            final boolean includeFridge = state.includeFridgeLeftovers;
            final PantryMatchIntelligenceUtil.MatchOptions optsSnapshot = copyOptions(state.options);

            diskExecutor.execute(() -> {
                List<String> extraNames = new ArrayList<>(
                        PantryMatchIntelligenceUtil.parseFreeformIngredientList(textSnapshot));
                if (includeFridge) {
                    for (BudgetPlanningAndHouseholdUtil.LeftoverEntry le
                            : BudgetPlanningAndHouseholdUtil.listLeftovers(activity)) {
                        if (!le.dishName.isEmpty()) {
                            extraNames.add(le.dishName);
                        }
                    }
                }

                PantryMatchIntelligenceUtil.MatchOptions unbucketed = copyOptions(optsSnapshot);
                unbucketed.bucket = PantryMatchIntelligenceUtil.MissingBucket.ALL;
                List<PantryMatchIntelligenceUtil.RichRecipeMatch> unbucketedMatches =
                        PantryMatchIntelligenceUtil.matchAdvanced(
                                state.recipes, state.pantry, extraNames, unbucketed);
                List<PantryMatchIntelligenceUtil.RichRecipeMatch> bucketedMatches =
                        PantryMatchIntelligenceUtil.matchAdvanced(
                                state.recipes, state.pantry, extraNames, optsSnapshot);

                int readyCount = 0;
                for (PantryMatchIntelligenceUtil.RichRecipeMatch m : unbucketedMatches) {
                    if (m.isReadyToCook()) readyCount++;
                }
                List<PantryMatchIntelligenceUtil.UnlockSuggestion> unlocks =
                        (bucketedMatches.isEmpty() || readyCount < 2)
                                ? PantryMatchIntelligenceUtil.suggestTopUnlockIngredients(unbucketedMatches, 3)
                                : Collections.emptyList();

                List<String> targets = !optsSnapshot.pinnedMustUse.isEmpty()
                        ? new ArrayList<>(optsSnapshot.pinnedMustUse)
                        : PantryMatchIntelligenceUtil.parseFreeformIngredientList(textSnapshot);
                List<PantryMatchIntelligenceUtil.ComboSuggestion> combos = targets.size() >= 2
                        ? PantryMatchIntelligenceUtil.findComboPairs(
                                state.recipes, targets, optsSnapshot.customSynonyms)
                        : Collections.emptyList();

                activity.runOnUiThread(() -> {
                    if (activity.isFinishing() || activity.isDestroyed() || gen != generation.get()) {
                        return;
                    }
                    state.allUnbucketedMatches = unbucketedMatches;
                    state.lastMatches = bucketedMatches;
                    adapter.submit(bucketedMatches);
                    txtSummary.setText(activity.getString(
                            R.string.pantry_pro_count_format, bucketedMatches.size()));

                    if (!unlocks.isEmpty()) {
                        StringBuilder sb = new StringBuilder(
                                activity.getString(R.string.pantry_pro_unlock_title));
                        for (PantryMatchIntelligenceUtil.UnlockSuggestion u : unlocks) {
                            sb.append(" ").append(activity.getString(
                                    R.string.pantry_pro_unlock_item, u.ingredientName, u.unlockedCount))
                                    .append(".");
                        }
                        txtRecovery.setText(sb.toString());
                        txtRecovery.setVisibility(View.VISIBLE);
                    } else {
                        txtRecovery.setVisibility(View.GONE);
                    }

                    if (!combos.isEmpty()) {
                        PantryMatchIntelligenceUtil.ComboSuggestion top = combos.get(0);
                        String comboLabel = top.first.getName() + " + " + top.second.getName();
                        txtCombo.setText(activity.getString(
                                R.string.receipt_scan_meta_store_format,
                                activity.getString(R.string.pantry_pro_combo_title), comboLabel));
                        txtCombo.setVisibility(View.VISIBLE);
                    } else {
                        txtCombo.setVisibility(View.GONE);
                    }

                    String pinText = state.options.pinnedMustUse.isEmpty()
                            ? activity.getString(R.string.pantry_pro_pin_btn)
                            : activity.getString(R.string.pantry_pro_pin_btn)
                            + " (" + state.options.pinnedMustUse.size() + ")";
                    chipPin.setText(pinText);
                });
            });
        };

        // Wire debounced input and controls so typing never blocks the UI thread.
        freeformInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                state.freeformText = s != null ? s.toString() : "";
                if (debouncedRef[0] != null) {
                    mainHandler.removeCallbacks(debouncedRef[0]);
                }
                debouncedRef[0] = () -> refreshRef[0].run();
                mainHandler.postDelayed(debouncedRef[0], 220L);
            }
        });

        chipSpeak.setOnClickListener(v -> callbacks.launchVoiceInput(spoken -> {
            if (spoken != null && !spoken.trim().isEmpty()) {
                freeformInput.setText(spoken.trim());
                PantryMatchIntelligenceUtil.recordRecentCombo(activity, spoken.trim());
                rebuildRecent.run();
            }
        }));

        chipPaste.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence text = cm.getPrimaryClip().getItemAt(0).coerceToText(activity);
                String pasted = text != null ? text.toString().trim() : "";
                if (!pasted.isEmpty()) {
                    List<String> parsed = PantryMatchIntelligenceUtil.parseFreeformIngredientList(pasted);
                    String joined = TextUtils.join(", ", parsed);
                    freeformInput.setText(joined);
                    PantryMatchIntelligenceUtil.recordRecentCombo(activity, joined);
                    rebuildRecent.run();
                    return;
                }
            }
            Toast.makeText(activity, R.string.receipt_scan_clipboard_empty, Toast.LENGTH_SHORT).show();
        });

        chipFridge.setOnCheckedChangeListener((b, checked) -> {
            state.includeFridgeLeftovers = checked;
            refreshRef[0].run();
        });
        chipSwaps.setOnCheckedChangeListener((b, checked) -> {
            state.options.allowSubstitutes = checked;
            refreshRef[0].run();
        });
        chipPin.setOnClickListener(v -> showPinIngredientsDialog(activity, state, refreshRef[0]));
        chipSyn.setOnClickListener(v -> showCustomSynonymDialog(activity, state, refreshRef[0]));

        bucketGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            int id = checkedIds.isEmpty() ? bAll.getId() : checkedIds.get(0);
            if (id == bReady.getId()) state.options.bucket = PantryMatchIntelligenceUtil.MissingBucket.READY;
            else if (id == bM1.getId()) state.options.bucket = PantryMatchIntelligenceUtil.MissingBucket.MISSING_1;
            else if (id == bM2.getId()) state.options.bucket = PantryMatchIntelligenceUtil.MissingBucket.MISSING_2;
            else if (id == bM3.getId()) state.options.bucket = PantryMatchIntelligenceUtil.MissingBucket.MISSING_3_PLUS;
            else state.options.bucket = PantryMatchIntelligenceUtil.MissingBucket.ALL;
            refreshRef[0].run();
        });

        btnSort.setOnClickListener(v -> {
            CharSequence[] labels = {
                    activity.getString(R.string.pantry_pro_sort_best),
                    activity.getString(R.string.pantry_pro_sort_fewest),
                    activity.getString(R.string.pantry_pro_sort_expiring),
                    activity.getString(R.string.pantry_pro_sort_fastest),
                    activity.getString(R.string.pantry_pro_sort_protein)
            };
            PantryMatchIntelligenceUtil.SortMode[] modes = PantryMatchIntelligenceUtil.SortMode.values();
            new MaterialAlertDialogBuilder(activity)
                    .setItems(labels, (dlg, idx) -> {
                        state.options.sortMode = modes[idx];
                        btnSort.setText(labels[idx]);
                        refreshRef[0].run();
                    }).show();
        });

        btnTime.setOnClickListener(v -> {
            CharSequence[] labels = {
                    activity.getString(R.string.pantry_pro_time_any),
                    activity.getString(R.string.pantry_pro_time_15),
                    activity.getString(R.string.pantry_pro_time_30)
            };
            int[] caps = {0, 15, 30};
            new MaterialAlertDialogBuilder(activity)
                    .setItems(labels, (dlg, idx) -> {
                        state.options.maxTotalMinutes = caps[idx];
                        btnTime.setText(labels[idx]);
                        refreshRef[0].run();
                    }).show();
        });

        btnCat.setOnClickListener(v -> {
            String[] keys = {"ALL", "Breakfast", "Main Course", "Snacks", "Beverages", "Side Dish"};
            CharSequence[] labels = {
                    activity.getString(R.string.pantry_pro_bucket_all),
                    activity.getString(R.string.cat_breakfast),
                    activity.getString(R.string.cat_main_course),
                    activity.getString(R.string.cat_snacks),
                    activity.getString(R.string.cat_beverages),
                    activity.getString(R.string.cat_side_dish)
            };
            new MaterialAlertDialogBuilder(activity)
                    .setItems(labels, (dlg, idx) -> {
                        state.options.categoryFilter = keys[idx];
                        btnCat.setText(labels[idx]);
                        refreshRef[0].run();
                    }).show();
        });

        refreshRef[0].run();

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.pantry_match_dialog_title)
                .setView(root)
                .setNegativeButton(R.string.action_close, null)
                .create();
        dialog.setOnDismissListener(d2 -> {
            generation.incrementAndGet();
            if (debouncedRef[0] != null) {
                mainHandler.removeCallbacks(debouncedRef[0]);
            }
            String text = state.freeformText != null ? state.freeformText.trim() : "";
            if (!text.isEmpty()) {
                PantryMatchIntelligenceUtil.recordRecentCombo(activity, text);
            }
        });
        dialog.show();
    }

    private static void showPinIngredientsDialog(
            Activity activity, DialogState state, Runnable onRefresh) {
        LinkedHashSet<String> choicesSet = new LinkedHashSet<>();
        for (PantryItemEntity p : state.pantry) {
            if (p != null && p.getName() != null && !p.getName().trim().isEmpty()) {
                choicesSet.add(p.getName().trim());
            }
        }
        choicesSet.addAll(PantryMatchIntelligenceUtil.parseFreeformIngredientList(state.freeformText));
        if (choicesSet.isEmpty()) {
            Toast.makeText(activity, R.string.toast_no_pantry_items, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] choices = choicesSet.toArray(new String[0]);
        boolean[] checked = new boolean[choices.length];
        for (int i = 0; i < choices.length; i++) {
            checked[i] = state.options.pinnedMustUse.contains(choices[i]);
        }
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.pantry_pro_pin_title)
                .setMultiChoiceItems(choices, checked, (dlg, which, isChecked) -> {
                    if (isChecked) {
                        state.options.pinnedMustUse.add(choices[which]);
                    } else {
                        state.options.pinnedMustUse.remove(choices[which]);
                    }
                })
                .setPositiveButton(android.R.string.ok, (dlg, w) -> onRefresh.run())
                .setNeutralButton(R.string.receipt_scan_clear_all, (dlg, w) -> {
                    state.options.pinnedMustUse.clear();
                    onRefresh.run();
                })
                .show();
    }

    private static void showCustomSynonymDialog(
            Activity activity, DialogState state, Runnable onRefresh) {
        float d = activity.getResources().getDisplayMetrics().density;
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        layout.setPadding(pad, Math.round(8 * d), pad, 0);

        EditText aliasInput = new EditText(activity);
        aliasInput.setHint(R.string.pantry_pro_synonym_alias_hint);
        EditText targetInput = new EditText(activity);
        targetInput.setHint(R.string.pantry_pro_synonym_target_hint);
        layout.addView(aliasInput);
        layout.addView(targetInput);

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.pantry_pro_synonyms_title)
                .setView(layout)
                .setPositiveButton(android.R.string.ok, (dlg, w) -> {
                    String alias = aliasInput.getText().toString().trim();
                    String target = targetInput.getText().toString().trim();
                    if (!alias.isEmpty() && !target.isEmpty()) {
                        PantryMatchIntelligenceUtil.saveCustomSynonym(activity, alias, target);
                        state.options.customSynonyms.put(
                                alias.toLowerCase(Locale.ROOT), target.toLowerCase(Locale.ROOT));
                        Toast.makeText(activity, R.string.pantry_pro_synonym_saved, Toast.LENGTH_SHORT).show();
                        onRefresh.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void showMatchAuditDialog(
            Activity activity,
            AppDatabase db,
            Executor diskExecutor,
            HostCallbacks callbacks,
            DialogState state,
            PantryMatchIntelligenceUtil.RichRecipeMatch match,
            Runnable onRefresh
    ) {
        float d = activity.getResources().getDisplayMetrics().density;
        ScrollView scroll = new ScrollView(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        box.setPadding(pad, Math.round(8 * d), pad, Math.round(8 * d));
        scroll.addView(box);

        appendSection(activity, box, R.string.pantry_pro_audit_matched, match.matchedFromPantry);
        if (!match.matchedViaSwap.isEmpty()) {
            appendSection(activity, box, R.string.pantry_pro_audit_swaps, match.matchedViaSwap);
        }
        if (!match.shortfallNotes.isEmpty()) {
            appendSection(activity, box, R.string.pantry_pro_audit_shortfalls, match.shortfallNotes);
        }
        if (!match.skippedOptional.isEmpty()) {
            appendSection(activity, box, R.string.pantry_pro_audit_optional, match.skippedOptional);
        }

        List<CheckBox> missingChecks = new ArrayList<>();
        if (!match.missingIngredients.isEmpty()) {
            TextView hdr = new TextView(activity);
            hdr.setText(R.string.pantry_pro_audit_missing);
            hdr.setTypeface(hdr.getTypeface(), Typeface.BOLD);
            hdr.setPadding(0, Math.round(8 * d), 0, Math.round(4 * d));
            box.addView(hdr);
            for (String miss : match.missingIngredients) {
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                CheckBox cb = new CheckBox(activity);
                cb.setText(miss);
                cb.setChecked(true);
                cb.setLayoutParams(new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                missingChecks.add(cb);
                row.addView(cb);

                MaterialButton btnSkip = makeCompactOutlinedBtn(activity, R.string.pantry_pro_skip_missing, d);
                btnSkip.setOnClickListener(v -> {
                    state.options.excludedIngredients.add(
                            PantryMatchIntelligenceUtil.cleanIngredientText(miss));
                    cb.setChecked(false);
                    cb.setEnabled(false);
                    Toast.makeText(activity, R.string.pantry_pro_skipped_toast, Toast.LENGTH_SHORT).show();
                    onRefresh.run();
                });
                row.addView(btnSkip);
                box.addView(row);
            }
        }

        int openServings = match.maxServableServings > 0
                ? match.maxServableServings
                : match.recipe.getServings();

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity)
                .setTitle(match.recipe.getName() + " (" + match.matchPercentage + "%)")
                .setView(scroll)
                .setPositiveButton(R.string.pantry_match_open_recipe,
                        (dlg, w) -> callbacks.openRecipe(match.recipe.getId(), openServings))
                .setNegativeButton(R.string.action_close, null);

        if (!match.missingIngredients.isEmpty()) {
            builder.setNeutralButton(R.string.pantry_match_add_missing, (dlg, w) -> {
                List<String> selected = new ArrayList<>();
                for (CheckBox cb : missingChecks) {
                    if (cb.isChecked() && cb.isEnabled()) {
                        selected.add(cb.getText().toString());
                    }
                }
                if (selected.isEmpty()) return;
                diskExecutor.execute(() -> {
                    List<GroceryItemEntity> selectedItems = new ArrayList<>();
                    for (String item : selected) {
                        selectedItems.add(new GroceryItemEntity(item, match.recipe.getName()));
                    }
                    GroceryRepository.AddResult addResult =
                            new GroceryRepository(db).addOrMerge(selectedItems);
                    int added = addResult.changedCount();
                    int skipped = addResult.duplicateCount;
                    int finalAdded = added;
                    int finalSkipped = skipped;
                    activity.runOnUiThread(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            Toast.makeText(activity, activity.getString(
                                    R.string.pantry_pro_added_dedup_toast, finalAdded, finalSkipped),
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                });
            });
        }
        builder.show();
    }

    private static void showAddToMealPlanPicker(
            Activity activity, AppDatabase db, Executor diskExecutor, RecipeEntity recipe) {
        String todayDay = new SimpleDateFormat("EEEE", Locale.ENGLISH).format(new Date());
        Calendar tomorrowCal = Calendar.getInstance();
        tomorrowCal.add(Calendar.DAY_OF_YEAR, 1);
        String tomorrowDay = new SimpleDateFormat("EEEE", Locale.ENGLISH).format(tomorrowCal.getTime());
        String[] days = {todayDay, todayDay, tomorrowDay, tomorrowDay};
        String[] slots = {"Lunch", "Dinner", "Lunch", "Dinner"};
        CharSequence[] labels = {
                todayDay + " Lunch", todayDay + " Dinner",
                tomorrowDay + " Lunch", tomorrowDay + " Dinner"
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(recipe.getName())
                .setItems(labels, (dlg, idx) -> diskExecutor.execute(() -> {
                    boolean inserted = db.mealPlanDao().insertIfRecipeExists(new MealPlanEntity(
                            days[idx], slots[idx], recipe.getId(), recipe.getName()));
                    activity.runOnUiThread(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            Toast.makeText(activity, inserted ? activity.getString(
                                    R.string.pantry_pro_planned_toast, days[idx], slots[idx])
                                    : activity.getString(R.string.toast_recipe_not_found),
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
                }))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static void logCookedLeftover(Activity activity, RecipeEntity recipe) {
        BudgetPlanningAndHouseholdUtil.addLeftoverToShelf(
                activity,
                new BudgetPlanningAndHouseholdUtil.LeftoverEntry(
                        recipe.getName(), System.currentTimeMillis(), 2));
        Toast.makeText(activity, R.string.pantry_pro_leftover_saved, Toast.LENGTH_SHORT).show();
    }

    private static void appendSection(
            Context ctx, LinearLayout parent, int titleRes, List<String> lines) {
        if (lines.isEmpty()) return;
        float d = ctx.getResources().getDisplayMetrics().density;
        TextView hdr = new TextView(ctx);
        hdr.setText(titleRes);
        hdr.setTypeface(hdr.getTypeface(), Typeface.BOLD);
        hdr.setPadding(0, Math.round(6 * d), 0, Math.round(2 * d));
        parent.addView(hdr);
        for (String line : lines) {
            TextView tv = new TextView(ctx);
            tv.setText(String.format(Locale.ROOT, "• %s", line));
            tv.setTextSize(13f);
            parent.addView(tv);
        }
    }

    private static MaterialButton makeCompactOutlinedBtn(Context ctx, int textRes, float d) {
        MaterialButton btn = new MaterialButton(
                ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btn.setText(textRes);
        btn.setTextSize(11f);
        btn.setMinHeight(Math.round(36 * d));
        btn.setMinWidth(0);
        btn.setPadding(Math.round(10 * d), 0, Math.round(10 * d), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(Math.round(4 * d));
        btn.setLayoutParams(lp);
        return btn;
    }

    private static Chip makeToggleChip(Context ctx, String text, boolean checked) {
        Chip chip = new Chip(ctx);
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(checked);
        return chip;
    }

    private static PantryMatchIntelligenceUtil.MatchOptions copyOptions(
            PantryMatchIntelligenceUtil.MatchOptions src) {
        PantryMatchIntelligenceUtil.MatchOptions dst = new PantryMatchIntelligenceUtil.MatchOptions();
        dst.allowSubstitutes = src.allowSubstitutes;
        dst.includeExpiringBoost = src.includeExpiringBoost;
        dst.applyVarietyPenalty = src.applyVarietyPenalty;
        dst.pinnedMustUse.addAll(src.pinnedMustUse);
        dst.excludedIngredients.addAll(src.excludedIngredients);
        dst.customSynonyms.putAll(src.customSynonyms);
        dst.categoryFilter = src.categoryFilter;
        dst.maxTotalMinutes = src.maxTotalMinutes;
        dst.bucket = src.bucket;
        dst.sortMode = src.sortMode;
        dst.nowMillis = src.nowMillis;
        return dst;
    }

    private interface MatchAction {
        void onAction(PantryMatchIntelligenceUtil.RichRecipeMatch match);
    }

    private static final class MatchCardAdapter extends RecyclerView.Adapter<MatchCardAdapter.VH> {
        private final Activity activity;
        private final float density;
        private final MatchAction onOpenAudit;
        private final MatchAction onCookScaled;
        private final MatchAction onPlan;
        private final MatchAction onLogLeftover;
        private final List<PantryMatchIntelligenceUtil.RichRecipeMatch> items = new ArrayList<>();

        MatchCardAdapter(Activity activity, float density,
                         MatchAction onOpenAudit, MatchAction onCookScaled,
                         MatchAction onPlan, MatchAction onLogLeftover) {
            this.activity = activity;
            this.density = density;
            this.onOpenAudit = onOpenAudit;
            this.onCookScaled = onCookScaled;
            this.onPlan = onPlan;
            this.onLogLeftover = onLogLeftover;
        }

        void submit(List<PantryMatchIntelligenceUtil.RichRecipeMatch> list) {
            int oldSize = items.size();
            items.clear();
            if (oldSize > 0) notifyItemRangeRemoved(0, oldSize);
            items.addAll(list);
            if (!items.isEmpty()) notifyItemRangeInserted(0, items.size());
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView card = new MaterialCardView(activity);
            RecyclerView.LayoutParams clp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = Math.round(8 * density);
            card.setLayoutParams(clp);
            card.setRadius(12 * density);
            card.setStrokeWidth(Math.round(1 * density));
            card.setStrokeColor(MaterialColors.getColor(
                    card, com.google.android.material.R.attr.colorOutlineVariant));

            LinearLayout body = new LinearLayout(activity);
            body.setOrientation(LinearLayout.VERTICAL);
            int p = Math.round(10 * density);
            body.setPadding(p, p, p, p);
            card.addView(body);

            LinearLayout top = new LinearLayout(activity);
            top.setOrientation(LinearLayout.HORIZONTAL);
            TextView title = new TextView(activity);
            title.setTextSize(15f);
            title.setTypeface(title.getTypeface(), Typeface.BOLD);
            title.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView pct = new TextView(activity);
            pct.setTextSize(13f);
            pct.setTypeface(pct.getTypeface(), Typeface.BOLD);
            top.addView(title);
            top.addView(pct);
            body.addView(top);

            LinearProgressIndicator bar = new LinearProgressIndicator(activity);
            bar.setMax(100);
            bar.setTrackStopIndicatorSize(0);
            bar.setTrackThickness(Math.round(6 * density));
            bar.setTrackCornerRadius(Math.round(3 * density));
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            barLp.topMargin = Math.round(6 * density);
            barLp.bottomMargin = Math.round(6 * density);
            bar.setLayoutParams(barLp);
            body.addView(bar);

            TextView meta = new TextView(activity);
            meta.setTextSize(12f);
            meta.setPadding(0, Math.round(2 * density), 0, 0);
            body.addView(meta);

            TextView hint = new TextView(activity);
            hint.setTextSize(12f);
            hint.setPadding(0, Math.round(2 * density), 0, 0);
            body.addView(hint);

            LinearLayout actions = new LinearLayout(activity);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            actions.setPadding(0, Math.round(6 * density), 0, 0);
            MaterialButton btnCook = makeCompactOutlinedBtn(activity, R.string.pantry_pro_cook_scaled, density);
            MaterialButton btnPlan = makeCompactOutlinedBtn(activity, R.string.pantry_pro_plan_slot, density);
            MaterialButton btnLeft = makeCompactOutlinedBtn(activity, R.string.pantry_pro_log_leftover, density);
            btnCook.setSingleLine(true);
            btnPlan.setSingleLine(true);
            btnLeft.setSingleLine(true);
            btnCook.setEllipsize(TextUtils.TruncateAt.END);
            btnLeft.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            LinearLayout.LayoutParams a2 = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f);
            a2.setMarginStart(Math.round(6 * density));
            LinearLayout.LayoutParams a3 = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.1f);
            a3.setMarginStart(Math.round(6 * density));
            btnCook.setLayoutParams(a1);
            btnPlan.setLayoutParams(a2);
            btnLeft.setLayoutParams(a3);
            actions.addView(btnCook);
            actions.addView(btnPlan);
            actions.addView(btnLeft);
            body.addView(actions);

            return new VH(card, title, pct, bar, meta, hint, btnCook, btnPlan, btnLeft);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            PantryMatchIntelligenceUtil.RichRecipeMatch m = items.get(position);
            h.title.setText(m.recipe.getName());
            String status = m.isReadyToCook()
                    ? activity.getString(R.string.pantry_match_ready_label)
                    : m.totalMatchedCount() + "/" + m.totalCountable + " (" + m.matchPercentage + "%)";
            h.pct.setText(status);
            h.bar.setProgress(m.matchPercentage);

            List<String> metaParts = new ArrayList<>();
            int mins = m.totalTimeMinutes();
            if (mins > 0) metaParts.add(mins + "m");
            if (m.recipe.getCalories() != null && !m.recipe.getCalories().trim().isEmpty()) {
                metaParts.add(m.recipe.getCalories().trim() + " kcal");
            }
            if (!m.expiringItemsUsed.isEmpty()) {
                metaParts.add(activity.getString(
                        R.string.pantry_pro_uses_expiring, m.expiringItemsUsed.size()));
            }
            if (m.maxServableServings > 0) {
                metaParts.add(activity.getString(
                        R.string.pantry_pro_max_servings,
                        m.maxServableServings, m.recipe.getServings()));
            }
            h.meta.setText(TextUtils.join(" • ", metaParts));
            h.meta.setVisibility(metaParts.isEmpty() ? View.GONE : View.VISIBLE);

            if (!m.missingIngredients.isEmpty()) {
                int show = Math.min(2, m.missingIngredients.size());
                String inline = TextUtils.join(", ", m.missingIngredients.subList(0, show));
                if (m.missingIngredients.size() > 2) inline += " +" + (m.missingIngredients.size() - 2);
                h.hint.setText(activity.getString(R.string.pantry_pro_missing_inline, inline));
                h.hint.setVisibility(View.VISIBLE);
            } else {
                h.hint.setVisibility(View.GONE);
            }

            int scaled = m.maxServableServings > 0 ? m.maxServableServings : m.recipe.getServings();
            h.btnCook.setText(activity.getString(R.string.pantry_pro_cook_scaled, scaled));
            h.card.setOnClickListener(v -> onOpenAudit.onAction(m));
            h.btnCook.setOnClickListener(v -> onCookScaled.onAction(m));
            h.btnPlan.setOnClickListener(v -> onPlan.onAction(m));
            h.btnLeft.setOnClickListener(v -> onLogLeftover.onAction(m));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final TextView title, pct, meta, hint;
            final LinearProgressIndicator bar;
            final MaterialButton btnCook, btnPlan, btnLeft;

            VH(MaterialCardView card, TextView title, TextView pct, LinearProgressIndicator bar,
               TextView meta, TextView hint, MaterialButton btnCook,
               MaterialButton btnPlan, MaterialButton btnLeft) {
                super(card);
                this.card = card;
                this.title = title;
                this.pct = pct;
                this.bar = bar;
                this.meta = meta;
                this.hint = hint;
                this.btnCook = btnCook;
                this.btnPlan = btnPlan;
                this.btnLeft = btnLeft;
            }
        }
    }
}
