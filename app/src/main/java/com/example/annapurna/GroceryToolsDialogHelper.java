// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.Intent;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Dialog helper providing multi shop grocery splitting and bulk buy unit price
 * comparison inside {@link GroceryListActivity}.
 */
public final class GroceryToolsDialogHelper {

    private GroceryToolsDialogHelper() {
    }

    public static void showMenu(Context context, List<GroceryItemEntity> items) {
        showMenu(context, items, null, null, null, null);
    }

    public static void showMenu(Context context, List<GroceryItemEntity> items, Runnable onScanBill) {
        showMenu(context, items, onScanBill, null, null, null);
    }

    public static void showMenu(
            Context context, List<GroceryItemEntity> items,
            Runnable onScanBill, Runnable onAisleOrderChanged) {
        showMenu(context, items, onScanBill, onAisleOrderChanged, null, null);
    }

    public static void showMenu(
            Context context, List<GroceryItemEntity> items,
            Runnable onScanBill, Runnable onAisleOrderChanged,
            Runnable onClearPurchased, Runnable onClearExpiredPantry) {
        if (context == null) return;
        List<CharSequence> optionsList = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        optionsList.add(context.getString(R.string.grocery_tools_opt_split_shop));
        actions.add(() -> showSplitByShopDialog(context, items));
        optionsList.add(context.getString(R.string.grocery_tools_opt_bulk_calc));
        actions.add(() -> showBulkCalculatorDialog(context));
        optionsList.add(context.getString(R.string.grocery_tools_opt_aisle_order));
        actions.add(() -> showAisleOrderDialog(context, onAisleOrderChanged));
        optionsList.add(context.getString(R.string.grocery_tools_opt_export_csv));
        actions.add(() -> {
            String csv = CookingCraftAndPantryUtil.toGroceryCsv(items);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/csv");
            share.putExtra(Intent.EXTRA_TEXT, csv);
            context.startActivity(Intent.createChooser(
                    share, context.getString(R.string.grocery_tools_opt_export_csv)));
        });
        if (onClearPurchased != null) {
            optionsList.add(context.getString(R.string.desc_clear_purchased));
            actions.add(onClearPurchased);
        }
        if (onClearExpiredPantry != null) {
            optionsList.add(context.getString(R.string.action_clear_expired_pantry));
            actions.add(onClearExpiredPantry);
        }
        optionsList.add(context.getString(R.string.smart_opt_nl_command));
        actions.add(() -> SmartIntelligenceDialogHelper.showNaturalCommandDialog(context));
        optionsList.add(context.getString(R.string.smart_lab_title));
        actions.add(() -> SmartLabDialogHelper.showGrocerySmartMenu(context));
        if (onScanBill != null) {
            optionsList.add(context.getString(R.string.receipt_scan_btn_short));
            actions.add(onScanBill);
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.grocery_tools_title)
                .setItems(optionsList.toArray(new CharSequence[0]),
                        (d, which) -> actions.get(which).run())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Localized label for a canonical aisle category name. */
    public static String localizedAisleLabel(Context context, String category) {
        if (category == null || category.trim().isEmpty()) return "";
        switch (category.trim()) {
            case "Produce":
                return context.getString(R.string.grocery_category_produce);
            case "Dairy":
                return context.getString(R.string.grocery_category_dairy);
            case "Spices":
                return context.getString(R.string.grocery_category_spices);
            case "Grains & Pulses":
            case "Grains":
                return context.getString(R.string.grocery_category_grains);
            default:
                return context.getString(R.string.grocery_category_general);
        }
    }

    /**
     * Reorder the store aisle walk order with move up and down buttons.
     * Every change saves at once and refreshes the list behind the dialog,
     * so category sorting follows the new order immediately.
     */
    public static void showAisleOrderDialog(Context context, Runnable onOrderChanged) {
        if (context == null) return;
        float density = context.getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        TextView message = new TextView(context);
        message.setText(R.string.grocery_aisle_order_message);
        message.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        message.setPadding(0, 0, 0, pad / 2);
        box.addView(message);

        LinearLayout rows = new LinearLayout(context);
        rows.setOrientation(LinearLayout.VERTICAL);
        box.addView(rows);

        List<String> order = GroceryMergeAndAisleHelper.loadAisleOrder(context);
        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            rows.removeAllViews();
            for (int i = 0; i < order.size(); i++) {
                final int index = i;
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight((int) (48 * density));

                TextView label = new TextView(context);
                label.setText(localizedAisleLabel(context, order.get(index)));
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
                row.addView(label, new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                MaterialButton btnUp = makeMoveButton(context, R.string.recipe_reorder_move_up);
                btnUp.setEnabled(index > 0);
                btnUp.setOnClickListener(v -> {
                    List<String> moved = GroceryMergeAndAisleHelper.moveAisle(order, index, -1);
                    order.clear();
                    order.addAll(moved);
                    GroceryMergeAndAisleHelper.saveAisleOrder(context, order);
                    if (onOrderChanged != null) onOrderChanged.run();
                    rebuild[0].run();
                });
                row.addView(btnUp);

                MaterialButton btnDown = makeMoveButton(context, R.string.recipe_reorder_move_down);
                btnDown.setEnabled(index < order.size() - 1);
                btnDown.setOnClickListener(v -> {
                    List<String> moved = GroceryMergeAndAisleHelper.moveAisle(order, index, 1);
                    order.clear();
                    order.addAll(moved);
                    GroceryMergeAndAisleHelper.saveAisleOrder(context, order);
                    if (onOrderChanged != null) onOrderChanged.run();
                    rebuild[0].run();
                });
                row.addView(btnDown);
                rows.addView(row);
            }
        };
        rebuild[0].run();

        ScrollView scroll = new ScrollView(context);
        scroll.addView(box);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.grocery_aisle_order_title)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.action_reset, (d, w) -> {
                    GroceryMergeAndAisleHelper.saveAisleOrder(
                            context, GroceryMergeAndAisleHelper.DEFAULT_AISLE_ORDER);
                    if (onOrderChanged != null) onOrderChanged.run();
                })
                .show();
    }

    private static MaterialButton makeMoveButton(Context context, int textRes) {
        MaterialButton button = new MaterialButton(
                context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(textRes);
        button.setMinHeight((int) (48 * context.getResources().getDisplayMetrics().density));
        return button;
    }

    public static void showSplitByShopDialog(Context context, List<GroceryItemEntity> items) {
        List<GroceryItemEntity> unchecked = new ArrayList<>();
        if (items != null) {
            for (GroceryItemEntity g : items) {
                if (g != null && !g.isPurchased()) unchecked.add(g);
            }
        }
        if (unchecked.isEmpty()) {
            Toast.makeText(context, R.string.grocery_tools_no_unchecked, Toast.LENGTH_SHORT).show();
            return;
        }
        Map<String, List<GroceryItemEntity>> grouped =
                WellnessNutritionAndGroceryUtil.splitGroceryByShop(unchecked);
        List<String> nonEmptyShops = new ArrayList<>();
        List<CharSequence> labels = new ArrayList<>();
        for (Map.Entry<String, List<GroceryItemEntity>> entry : grouped.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                nonEmptyShops.add(entry.getKey());
                labels.add(entry.getKey() + " (" + entry.getValue().size() + ")");
            }
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.grocery_tools_opt_split_shop)
                .setItems(labels.toArray(new CharSequence[0]), (d, idx) -> {
                    String shop = nonEmptyShops.get(idx);
                    List<GroceryItemEntity> shopItems = grouped.get(shop);
                    StringBuilder sb = new StringBuilder(shop).append(":\n");
                    if (shopItems != null) {
                        for (GroceryItemEntity g : shopItems) {
                            sb.append("* ").append(g.getName()).append("\n");
                        }
                    }
                    String text = sb.toString().trim();
                    new MaterialAlertDialogBuilder(context)
                            .setTitle(shop)
                            .setMessage(text)
                            .setPositiveButton(R.string.grocery_tools_share_btn, (sd, sw) -> {
                                Intent share = new Intent(Intent.ACTION_SEND);
                                share.setType("text/plain");
                                share.putExtra(Intent.EXTRA_TEXT, text);
                                context.startActivity(Intent.createChooser(share, shop));
                            })
                            .setNegativeButton(android.R.string.ok, null)
                            .show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    public static void showBulkCalculatorDialog(Context context) {
        int pad = (int) (16 * context.getResources().getDisplayMetrics().density);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad / 2, pad, 0);

        EditText edtGramsA = makeDecimalInput(context, R.string.grocery_bulk_weight_a_hint);
        EditText edtPriceA = makeDecimalInput(context, R.string.grocery_bulk_price_a_hint);
        EditText edtGramsB = makeDecimalInput(context, R.string.grocery_bulk_weight_b_hint);
        EditText edtPriceB = makeDecimalInput(context, R.string.grocery_bulk_price_b_hint);
        box.addView(edtGramsA);
        box.addView(edtPriceA);
        box.addView(edtGramsB);
        box.addView(edtPriceB);

        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.grocery_tools_opt_bulk_calc)
                .setView(box)
                .setPositiveButton(R.string.grocery_bulk_compare_btn, (d, w) -> {
                    double ga = parsePositive(edtGramsA);
                    double pa = parsePositive(edtPriceA);
                    double gb = parsePositive(edtGramsB);
                    double pb = parsePositive(edtPriceB);
                    if (ga <= 0 || pa <= 0 || gb <= 0 || pb <= 0) {
                        Toast.makeText(context, R.string.grocery_bulk_invalid_input, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String packA = context.getString(R.string.grocery_bulk_pack_a);
                    String packB = context.getString(R.string.grocery_bulk_pack_b);
                    WellnessNutritionAndGroceryUtil.BulkComparison cmp =
                            WellnessNutritionAndGroceryUtil.compareBulkPrices(packA, ga, pa, packB, gb, pb);
                    String msg = context.getString(
                            R.string.grocery_bulk_result_format,
                            cmp.winnerLabel,
                            cmp.percentSaved,
                            cmp.unitPriceAPer100g,
                            cmp.unitPriceBPer100g);
                    new MaterialAlertDialogBuilder(context)
                            .setTitle(R.string.grocery_tools_opt_bulk_calc)
                            .setMessage(msg)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static EditText makeDecimalInput(Context context, int hintRes) {
        EditText edit = new EditText(context);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        edit.setHint(hintRes);
        return edit;
    }

    private static double parsePositive(EditText edit) {
        String raw = edit.getText() == null ? "" : edit.getText().toString().trim();
        if (raw.isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
