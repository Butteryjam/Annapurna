// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class DialogUiTest {

    private static int resolveStyle(Context context, int attr) {
        TypedValue value = new TypedValue();
        assertTrue(context.getTheme().resolveAttribute(attr, value, true));
        return value.resourceId;
    }

    @Test
    public void appThemeRoutesDialogsMenusSheetsAndFieldsToSharedLook() {
        try (ActivityController<AboutActivity> controller =
                     Robolectric.buildActivity(AboutActivity.class)) {
            AboutActivity activity = controller.setup().get();
            assertEquals(R.style.ThemeOverlay_Annapurna_Dialog, resolveStyle(activity,
                    com.google.android.material.R.attr.materialAlertDialogTheme));
            assertEquals(R.style.ThemeOverlay_Annapurna_BottomSheet, resolveStyle(activity,
                    com.google.android.material.R.attr.bottomSheetDialogTheme));
            assertEquals(R.style.Widget_Annapurna_PopupMenu, resolveStyle(activity,
                    androidx.appcompat.R.attr.popupMenuStyle));
            assertEquals(R.style.Widget_Annapurna_TextInputLayout, resolveStyle(activity,
                    com.google.android.material.R.attr.textInputStyle));
            assertEquals(R.style.Widget_Annapurna_DialogInput, resolveStyle(activity,
                    android.R.attr.editTextStyle));
        }
    }

    @Test
    @Config(qualifiers = "hi")
    public void labelledInputKeepsHindiLabelVisibleAboveOutlinedField() {
        Context context = RuntimeEnvironment.getApplication();
        context.setTheme(R.style.Theme_Annapurna);
        LinearLayout box = DialogUi.container(context);
        String label = context.getString(R.string.planner_target_calories_hint);
        assertEquals("कैलोरी लक्ष्य (kcal)", label);
        EditText edit = DialogUi.addLabelledInput(
                box, label, "2000", InputType.TYPE_CLASS_NUMBER);
        assertEquals(2, box.getChildCount());
        assertEquals(label, ((TextView) box.getChildAt(0)).getText().toString());
        assertEquals("2000", edit.getText().toString());
        assertEquals(label, edit.getContentDescription().toString());
        assertEquals(DialogUi.dp(context, 24), box.getPaddingLeft());
        assertEquals(DialogUi.dp(context, 24), box.getPaddingRight());
    }

    @Test
    public void optionsDialogUsesAppRowsAndReportsSelection() {
        try (ActivityController<AboutActivity> controller =
                     Robolectric.buildActivity(AboutActivity.class)) {
            AboutActivity activity = controller.setup().get();
            AtomicInteger selected = new AtomicInteger(-1);
            AlertDialog dialog = DialogUi.showOptions(activity, "Share meal plan",
                    new CharSequence[]{"Share today", "Share this week"}, selected::set);
            assertTrue(dialog.isShowing());
            TextView row = findText(dialog.getWindow().getDecorView(), "Share this week");
            assertNotNull(row);
            assertTrue(row.getMinHeight() >= DialogUi.dp(activity, 56));
            row.performClick();
            assertEquals(1, selected.get());
            assertFalse(dialog.isShowing());
            assertNotNull(DialogUi.bottomSheet(activity));
            assertNotNull(DialogUi.popupMenu(activity, activity.findViewById(android.R.id.content)));
        }
    }

    private static TextView findText(View root, String text) {
        if (root instanceof TextView && text.equals(((TextView) root).getText().toString())) {
            return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
