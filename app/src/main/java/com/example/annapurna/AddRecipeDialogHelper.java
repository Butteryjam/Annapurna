// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.widget.Toast;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

/**
 * Dialog helper extracted from {@link AddRecipeActivity} to keep the activity
 * focused on lifecycle, validation, and saving.
 */
public final class AddRecipeDialogHelper {

    public interface SelectiveApplyCallback {
        void onApply(boolean titleChef, boolean ingredients, boolean instructions,
                     boolean notes, boolean nutrition);
    }

    public interface ShareActionCallback {
        void onImportNow(String url);
        void onQueueSaved(String url);
        void onOpenForm(String url);
    }

    private AddRecipeDialogHelper() {
    }

    public static void showSelectiveImportDiffDialog(
            Context context,
            WebRecipeParserUtil.ParsedWebRecipe parsed,
            SelectiveApplyCallback callback) {
        String[] labels = {
                context.getString(R.string.diff_field_title_chef),
                context.getString(R.string.diff_field_ingredients),
                context.getString(R.string.diff_field_instructions),
                context.getString(R.string.diff_field_notes),
                context.getString(R.string.diff_field_nutrition)
        };
        boolean[] checked = {
                !parsed.name.isEmpty(),
                !parsed.ingredients.isEmpty(),
                !parsed.instructions.isEmpty(),
                !parsed.notes.isEmpty(),
                !parsed.calories.isEmpty() || !parsed.protein.isEmpty()
        };
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.dialog_replace_fields_title)
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.action_apply, (d, w) ->
                        callback.onApply(checked[0], checked[1], checked[2], checked[3], checked[4]))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showShareQuickSaveSheet(
            Context context,
            String extractedUrl,
            ShareActionCallback callback) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.share_sheet_quick_save_title)
                .setMessage(extractedUrl)
                .setPositiveButton(R.string.share_sheet_import_now, (d, w) -> callback.onImportNow(extractedUrl))
                .setNeutralButton(R.string.share_sheet_save_to_queue, (d, w) -> {
                    ImportQueueStore.enqueue(context, extractedUrl);
                    Toast.makeText(context, R.string.share_sheet_queued_toast, Toast.LENGTH_SHORT).show();
                    callback.onQueueSaved(extractedUrl);
                })
                .setNegativeButton(R.string.share_sheet_open_form, (d, w) -> callback.onOpenForm(extractedUrl))
                .show();
    }

    public static void showMultiUrlPicker(
            Context context,
            List<String> urls,
            java.util.function.Consumer<String> onSelected) {
        String[] choices = urls.toArray(new String[0]);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.share_multi_url_title)
                .setItems(choices, (d, idx) -> onSelected.accept(choices[idx]))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void attachQuickUnitChipsBar(
            Context context, android.widget.EditText targetEditText) {
        if (context == null || targetEditText == null) return;
        android.view.ViewParent parent = targetEditText.getParent();
        if (!(parent instanceof android.view.ViewGroup)) return;
        android.view.ViewParent outer = ((android.view.ViewGroup) parent).getParent();
        if (!(outer instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup layout = (android.view.ViewGroup) outer;
        android.view.ViewParent cardParent = layout.getParent();
        if (!(cardParent instanceof android.widget.LinearLayout)) return;
        android.widget.LinearLayout container = (android.widget.LinearLayout) cardParent;
        int insertIndex = container.indexOfChild(layout);
        if (insertIndex < 0) return;

        android.widget.HorizontalScrollView scroll = new android.widget.HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        com.google.android.material.chip.ChipGroup chips =
                new com.google.android.material.chip.ChipGroup(context);
        chips.setSingleLine(true);
        for (String unit : RecipeCraftMediaAndDiffUtil.QUICK_UNIT_CHIPS) {
            com.google.android.material.chip.Chip chip =
                    new com.google.android.material.chip.Chip(context);
            chip.setText(unit);
            chip.setOnClickListener(v -> {
                android.text.Editable editable = targetEditText.getText();
                if (editable == null) return;
                int start = Math.max(0, targetEditText.getSelectionStart());
                int end = Math.max(0, targetEditText.getSelectionEnd());
                editable.replace(Math.min(start, end), Math.max(start, end), unit + " ");
            });
            chips.addView(chip);
        }
        scroll.addView(chips);
        container.addView(scroll, insertIndex);
    }

    public static void showNearDuplicateConfirmDialog(
            Context context,
            List<RecipeCraftMediaAndDiffUtil.DuplicateCandidate> dupes,
            Runnable onSaveAnyway,
            Runnable onCancel) {
        StringBuilder sb = new StringBuilder();
        sb.append(context.getString(R.string.add_recipe_duplicate_message)).append("\n\n");
        for (RecipeCraftMediaAndDiffUtil.DuplicateCandidate c : dupes) {
            sb.append(String.format(java.util.Locale.ROOT, "* %s (%.0f%%)\n",
                    c.existing.getName(), c.similarity * 100.0));
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.add_recipe_duplicate_title)
                .setMessage(sb.toString().trim())
                .setPositiveButton(R.string.add_recipe_save_anyway, (d, w) -> onSaveAnyway.run())
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    if (onCancel != null) onCancel.run();
                })
                .setOnCancelListener(d -> {
                    if (onCancel != null) onCancel.run();
                })
                .show();
    }
}
