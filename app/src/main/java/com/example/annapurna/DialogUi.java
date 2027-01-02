// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Single entry point for programmatic dialogs, menus and bottom sheets so
 * they all share the app theme (see res/values/dialog_themes.xml): same
 * surface, typography, spacing, buttons, labels and outlined fields in
 * every spice theme, dark mode and language. Custom dialog content must
 * be built with {@link #context(Context)} (or these helpers) - views made
 * with a plain activity context miss the dialog widget styles.
 */
public final class DialogUi {

    public interface OnOptionSelected {
        void onOptionSelected(int which);
    }

    private DialogUi() {
    }

    public static Context context(Context base) {
        return new ContextThemeWrapper(base, R.style.ThemeOverlay_Annapurna_Dialog);
    }

    public static MaterialAlertDialogBuilder builder(Context base) {
        return new MaterialAlertDialogBuilder(base, R.style.ThemeOverlay_Annapurna_Dialog);
    }

    public static BottomSheetDialog bottomSheet(Context base) {
        return new BottomSheetDialog(base, R.style.ThemeOverlay_Annapurna_BottomSheet);
    }

    public static PopupMenu popupMenu(Context base, View anchor) {
        return new PopupMenu(context(base), anchor);
    }

    /** Vertical dialog body with the app's 24dp side spacing. */
    public static LinearLayout container(Context base) {
        LinearLayout box = new LinearLayout(context(base));
        box.setOrientation(LinearLayout.VERTICAL);
        int side = dp(base, 24);
        box.setPadding(side, dp(base, 8), side, dp(base, 8));
        return box;
    }

    public static TextView message(Context base, CharSequence text) {
        TextView view = new TextView(context(base));
        TextViewCompat.setTextAppearance(view, R.style.TextAppearance_Annapurna_DialogBody);
        view.setText(text);
        return view;
    }

    public static TextView label(Context base, CharSequence text) {
        TextView view = new TextView(context(base));
        TextViewCompat.setTextAppearance(view, R.style.TextAppearance_Annapurna_DialogLabel); view.setPadding(0, dp(base, 16), 0, dp(base, 8));
        view.setText(text);
        return view;
    }

    /** Outlined field; the label stays visible above it, unlike a hint. */
    public static EditText input(Context base, CharSequence hint, CharSequence value, int inputType) {
        EditText edit = new EditText(context(base));
        edit.setHint(hint);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        edit.setMinHeight(dp(base, 56));
        edit.setSelectAllOnFocus(true);
        if (value != null) {
            edit.setText(value);
            edit.setSelection(edit.getText().length());
        }
        return edit;
    }

    /** Adds a visible label plus outlined field to {@code box}; returns the field. */
    public static EditText addLabelledInput(LinearLayout box, CharSequence label,
                                            CharSequence value, int inputType) {
        Context base = box.getContext();
        TextView labelView = label(base, label);
        LinearLayout.LayoutParams labelParams = matchWrap();
        labelParams.topMargin = 0;
        labelParams.bottomMargin = 0;
        box.addView(labelView, labelParams);
        EditText edit = input(base, label, value, inputType);
        edit.setContentDescription(label);
        box.addView(edit, matchWrap());
        return edit;
    }

    public static MaterialCheckBox checkBox(Context base, CharSequence text) {
        MaterialCheckBox box = new MaterialCheckBox(context(base));
        box.setText(text);
        return box;
    }

    /**
     * Option list styled like the app's rows (56dp, 24dp sides, dividers,
     * ripple) instead of the platform's plain setItems list.
     */
    public static AlertDialog showOptions(Context base, CharSequence title,
                                          CharSequence[] items, OnOptionSelected listener) {
        LinearLayout list = new LinearLayout(context(base));
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(base, 8), 0, dp(base, 8));
        AlertDialog dialog = builder(base)
                .setTitle(title)
                .setView(list)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        for (int i = 0; i < items.length; i++) {
            final int which = i;
            TextView row = new TextView(context(base));
            TextViewCompat.setTextAppearance(row, R.style.TextAppearance_Annapurna_DialogListItem);
            row.setText(items[i]);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(dp(base, 56));
            row.setPadding(dp(base, 24), dp(base, 12), dp(base, 24), dp(base, 12));
            row.setClickable(true);
            row.setFocusable(true);
            TypedValue ripple = new TypedValue();
            if (base.getTheme().resolveAttribute(
                    android.R.attr.selectableItemBackground, ripple, true)) {
                row.setBackgroundResource(ripple.resourceId);
            }
            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (listener != null) listener.onOptionSelected(which);
            });
            list.addView(row, matchWrap());
            if (i < items.length - 1) {
                View divider = new View(context(base));
                divider.setBackgroundColor(
                        ThemeHelper.resolveColorAttr(base, R.attr.kitchenOutline));
                LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(base, 1)));
                dividerParams.setMarginStart(dp(base, 24));
                dividerParams.setMarginEnd(dp(base, 24));
                list.addView(divider, dividerParams);
            }
        }
        dialog.show();
        return dialog;
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static int dp(Context base, int value) {
        return Math.round(value * base.getResources().getDisplayMetrics().density);
    }
}
