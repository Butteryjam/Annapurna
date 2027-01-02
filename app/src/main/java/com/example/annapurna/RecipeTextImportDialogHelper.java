// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

/** Input and editable preview for the offline plain-text recipe import flow. */
public final class RecipeTextImportDialogHelper {

    public interface OnUseInFormListener {
        void onUseInForm(String title, String ingredients, String instructions);
    }

    private RecipeTextImportDialogHelper() {
    }

    public static void showInputDialog(Context context, OnUseInFormListener listener) {
        LinearLayout content = verticalLayout(context);
        TextView helper = new TextView(context);
        helper.setText(R.string.paste_recipe_text_helper);
        helper.setTextColor(ThemeHelper.resolveColorAttr(context, R.attr.kitchenTextSecondary));
        helper.setTextSize(13f);
        content.addView(helper, matchWrap());

        TextInputLayout inputLayout = createField(context, R.string.hint_paste_recipe_text);
        TextInputEditText input = createEditText(context, true, 9);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        inputLayout.addView(input, matchWrap());
        LinearLayout.LayoutParams inputParams = matchWrap();
        inputParams.topMargin = dp(context, 10);
        content.addView(inputLayout, inputParams);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.dialog_paste_recipe_text_title)
                .setView(content)
                .setPositiveButton(R.string.action_parse_recipe_text, null)
                .setNeutralButton(R.string.action_clear_pasted_recipe_text, null)
                .setNegativeButton(R.string.action_cancel, null);
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> input.setText(""));
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String rawText = input.getText() == null ? "" : input.getText().toString();
                if (rawText.trim().isEmpty()) {
                    Toast.makeText(context, R.string.toast_paste_recipe_text_empty, Toast.LENGTH_SHORT).show();
                    input.requestFocus();
                    return;
                }
                RecipeTextParser.ParsedRecipe parsed = RecipeTextParser.parse(rawText);
                dialog.dismiss();
                showPreviewDialog(context, parsed, listener);
            });
        });
        dialog.show();
    }

    public static void showPreviewDialog(Context context, RecipeTextParser.ParsedRecipe parsed,
                                         OnUseInFormListener listener) {
        LinearLayout fields = verticalLayout(context);
        TextView helper = new TextView(context);
        helper.setText(R.string.paste_recipe_preview_helper);
        helper.setTextColor(ThemeHelper.resolveColorAttr(context, R.attr.kitchenTextSecondary));
        helper.setTextSize(13f);
        fields.addView(helper, matchWrap());

        TextInputEditText title = addField(context, fields, R.string.paste_recipe_title_field,
                parsed.getTitle(), false, 1);
        TextInputEditText ingredients = addField(context, fields, R.string.paste_recipe_ingredients_field,
                parsed.getIngredientsText(), true, 4);
        TextInputEditText instructions = addField(context, fields, R.string.paste_recipe_instructions_field,
                parsed.getInstructionsText(), true, 4);
        TextInputEditText leftovers = addField(context, fields, R.string.paste_recipe_leftovers_field,
                parsed.getLeftoversText(), true, 3);

        fields.addView(actionButton(context, R.string.action_paste_move_to_ingredients, v -> {
            appendText(ingredients, textOf(leftovers));
            leftovers.setText("");
        }), topMargin(context, 8));
        fields.addView(actionButton(context, R.string.action_paste_move_to_instructions, v -> {
            appendText(instructions, textOf(leftovers));
            leftovers.setText("");
        }), topMargin(context, 4));
        fields.addView(actionButton(context, R.string.action_paste_clear_leftovers,
                v -> leftovers.setText("")), topMargin(context, 4));

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(context, 24), 0, dp(context, 24), dp(context, 4));
        scroll.addView(fields, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        int maxHeight = Math.max(dp(context, 300),
                Math.round(context.getResources().getDisplayMetrics().heightPixels * 0.62f));

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.dialog_recipe_text_preview_title)
                .setView(scroll)
                .setPositiveButton(R.string.action_paste_use_in_form, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    if (!textOf(leftovers).isEmpty()) {
                        Toast.makeText(context, R.string.toast_paste_review_leftovers,
                                Toast.LENGTH_LONG).show();
                        leftovers.requestFocus();
                        return;
                    }
                    if (listener != null) {
                        listener.onUseInForm(textOf(title), textOf(ingredients), textOf(instructions));
                    }
                    dialog.dismiss();
                }));
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 32), dp(context, 560)),
                    Math.min(maxHeight, context.getResources().getDisplayMetrics().heightPixels - dp(context, 48)));
        }
    }

    private static TextInputEditText addField(Context context, LinearLayout parent, int hint,
                                               String value, boolean multiline, int minLines) {
        TextInputLayout wrapper = createField(context, hint);
        TextInputEditText editText = createEditText(context, multiline, minLines);
        editText.setText(value == null ? "" : value);
        wrapper.addView(editText, matchWrap());
        parent.addView(wrapper, topMargin(context, 12));
        return editText;
    }

    private static TextInputLayout createField(Context context, int hint) {
        TextInputLayout wrapper = new TextInputLayout(context, null,
                com.google.android.material.R.attr.textInputStyle);
        wrapper.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        wrapper.setHint(hint);
        return wrapper;
    }

    private static TextInputEditText createEditText(Context context, boolean multiline, int minLines) {
        TextInputEditText editText = new TextInputEditText(context);
        editText.setTextColor(ThemeHelper.resolveColorAttr(context, R.attr.kitchenTextMain));
        if (multiline) {
            editText.setGravity(android.view.Gravity.TOP);
            editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            editText.setMinLines(minLines);
            editText.setMaxLines(Math.max(minLines, 8));
        } else {
            editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            editText.setSingleLine(true);
        }
        return editText;
    }

    private static MaterialButton actionButton(Context context, int label, View.OnClickListener listener) {
        MaterialButton button = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        return button;
    }

    private static LinearLayout verticalLayout(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(0, dp(context, 8), 0, 0);
        return layout;
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams topMargin(Context context, int marginDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(context, marginDp);
        return params;
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static String textOf(EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private static void appendText(EditText target, String addition) {
        if (addition == null || addition.trim().isEmpty()) return;
        String current = textOf(target);
        target.setText(current.isEmpty() ? addition.trim() : current + "\n" + addition.trim());
        target.setSelection(target.length());
    }
}
