// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.DatePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.annapurna.databinding.ActivityGroceryListBinding;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;

public class GroceryListActivity extends BaseActivity {

    private static final String TAG = "ReceiptOcr";
    static final int SORT_DEFAULT = GroceryGroupingHelper.SORT_DEFAULT;
    static final int SORT_AZ = GroceryGroupingHelper.SORT_AZ;
    static final int SORT_CATEGORY = GroceryGroupingHelper.SORT_CATEGORY;
    private static final String MIME_TEXT_PLAIN = "text/plain";
    private static final String STATE_SORT_MODE = "state_sort_mode";

    private ActivityGroceryListBinding binding;
    private GroceryAdapter groceryAdapter;
    private List<GroceryItemEntity> currentGroceryItems = new ArrayList<>();
    private int currentSortMode = SORT_DEFAULT;
    private List<String> aisleOrder = GroceryMergeAndAisleHelper.DEFAULT_AISLE_ORDER;
    private String selectedCategory;
    private AppDatabase db;
    private PantryStockAlerts stockAlerts;
    private ExecutorService diskExecutor;
    private boolean askedNotificationPermissionThisSession = false;
    private final java.util.concurrent.atomic.AtomicBoolean groceryAddInFlight =
            new java.util.concurrent.atomic.AtomicBoolean();

    private Runnable pendingBillAddedCallback;
    private android.net.Uri pendingReceiptCameraUri;
    private java.io.File pendingReceiptCameraFile;
    private android.net.Uri lastReceiptSourceUri;
    private boolean pendingReceiptIsPdf = false;
    private boolean pendingAddPageMode = false;
    private List<BillTextParserUtil.ParsedBillItem> stitchedBillItems;
    private PantrySuggestionsDialogHelper.VoiceResultListener pendingVoiceListener;
    private java.util.concurrent.Future<?> receiptOcrFuture;
    private java.util.concurrent.atomic.AtomicBoolean receiptOcrCancelToken;

    private final ActivityResultLauncher<android.content.Intent> voiceInputLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null
                        && pendingVoiceListener != null) {
                    ArrayList<String> matches = result.getData().getStringArrayListExtra(
                            android.speech.RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty()) {
                        pendingVoiceListener.onSpokenText(matches.get(0));
                    }
                }
                pendingVoiceListener = null;
            });

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                boolean granted = Boolean.TRUE.equals(isGranted);
                NotificationPermissionHelper.onPermissionResult(this, granted);
                if (granted && diskExecutor != null) {
                    diskExecutor.execute(() -> {
                        PantryExpiryNotifier.checkAndNotify(getApplicationContext());
                        List<PantryItemEntity> items = db.pantryDao().getAllPantryItemsList();
                        runOnUiThread(() -> items.forEach(stockAlerts::check));
                    });
                }
            });

    private final ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest>
            receiptPhotoPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) {
                    lastReceiptSourceUri = uri;
                    pendingReceiptIsPdf = false;
                    runReceiptOcrOnUri(uri, false, new ReceiptPhotoOcrHelper.ScanOptions(), pendingBillAddedCallback);
                }
            });

    private final ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest>
            receiptBatchPhotoPickerLauncher = registerForActivityResult(
            new ActivityResultContracts.PickMultipleVisualMedia(
                    ReceiptScannerDialogHelper.MAX_BATCH_PHOTOS), uris -> {
                List<android.net.Uri> batch =
                        ReceiptScannerDialogHelper.capBatchSelection(uris);
                if (!batch.isEmpty()) {
                    runBatchReceiptOcr(batch, pendingBillAddedCallback);
                }
            });

    private final ActivityResultLauncher<String[]> receiptPdfPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    lastReceiptSourceUri = uri;
                    pendingReceiptIsPdf = true;
                    runReceiptOcrOnUri(uri, true, new ReceiptPhotoOcrHelper.ScanOptions(), pendingBillAddedCallback);
                }
            });

    private final ActivityResultLauncher<android.net.Uri> receiptCameraLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (Boolean.TRUE.equals(success) && pendingReceiptCameraUri != null) {
                    lastReceiptSourceUri = pendingReceiptCameraUri;
                    pendingReceiptIsPdf = false;
                    runReceiptOcrOnUri(pendingReceiptCameraUri, false,
                            new ReceiptPhotoOcrHelper.ScanOptions(), pendingBillAddedCallback);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int savedSort = getPreferences(MODE_PRIVATE).getInt(STATE_SORT_MODE, SORT_DEFAULT);
        currentSortMode = savedInstanceState == null ? savedSort
                : savedInstanceState.getInt(STATE_SORT_MODE, savedSort);
        if (currentSortMode != SORT_AZ && currentSortMode != SORT_CATEGORY) {
            currentSortMode = SORT_DEFAULT;
        }
        if (savedInstanceState != null) {
            String uriStr = savedInstanceState.getString("PENDING_CAMERA_URI", null);
            if (uriStr != null) {
                pendingReceiptCameraUri = android.net.Uri.parse(uriStr);
            }
            String fileStr = savedInstanceState.getString("PENDING_CAMERA_FILE", null);
            if (fileStr != null) {
                pendingReceiptCameraFile = new java.io.File(fileStr);
            }
        }
        binding = ActivityGroceryListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        aisleOrder = GroceryMergeAndAisleHelper.loadAisleOrder(this);
        stockAlerts = new PantryStockAlerts(this);
        db = AppDatabase.getInstance(getApplicationContext());
        diskExecutor = ((AnnapurnaApp) getApplication()).getDiskIOExecutor();

        binding.btnGroceryBack.setOnClickListener(v -> finish());
        AccessibilityUtils.setHeading(binding.tvProgressTitle);
        updateSortDescription();

        binding.rvGroceryList.setLayoutManager(new LinearLayoutManager(this));
        groceryAdapter = new GroceryAdapter(new GroceryAdapter.OnGroceryItemClickListener() {
            @Override
            public void onItemCheckChanged(GroceryItemEntity item, boolean isChecked) {
                diskExecutor.execute(() -> db.groceryDao().updatePurchasedStatus(item.getId(), isChecked));
                AccessibilityUtils.announce(binding.getRoot(), getString(
                        isChecked
                                ? R.string.announce_grocery_purchased
                                : R.string.announce_grocery_not_purchased,
                        item.getName()));
            }

            @Override
            public void onItemDeleted(GroceryItemEntity item) {
                deleteGroceryItemWithUndo(item);
            }
        });
        binding.rvGroceryList.setAdapter(groceryAdapter);

        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                0,
                ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
        ) {
            @Override
            public boolean onMove(
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder,
                    @NonNull RecyclerView.ViewHolder target
            ) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int pos = viewHolder.getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    List<GroceryGroupingHelper.Row> items = groceryAdapter.getCurrentList();
                    if (pos < items.size()) {
                        deleteGroceryItemWithUndo(items.get(pos).item);
                    }
                }
            }
        }).attachToRecyclerView(binding.rvGroceryList);

        binding.btnAddGroceryItem.setOnClickListener(v -> addManualGroceryItem());
        binding.etAddGroceryItem.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addManualGroceryItem();
                return true;
            }
            return false;
        });
        binding.btnSortGrocery.setOnClickListener(this::showSortMenu);
        binding.btnCopyGrocery.setOnClickListener(v -> copyGroceryList());
        binding.btnShareGrocery.setOnClickListener(v -> shareGroceryList());
        binding.btnShareGrocery.setOnLongClickListener(v -> {
            GroceryToolsDialogHelper.showMenu(this, currentGroceryItems,
                    () -> showImportBillToPantryDialog(() -> {}),
                    this::onAisleOrderChanged,
                    this::confirmClearPurchasedItems,
                    this::clearExpiredPantryItems);
            return true;
        });
        binding.btnGroceryMore.setOnClickListener(v ->
                GroceryToolsDialogHelper.showMenu(this, currentGroceryItems,
                        () -> showImportBillToPantryDialog(() -> {}),
                        this::onAisleOrderChanged,
                        this::confirmClearPurchasedItems,
                        this::clearExpiredPantryItems));
        binding.btnScanBillToPantry.setOnClickListener(v ->
                showImportBillToPantryDialog(() -> {}));
        handleIncomingReceiptShareIntent(getIntent());
        wireQuickStapleChip(binding.chipStapleMilk, getString(R.string.grocery_staple_milk));
        wireQuickStapleChip(binding.chipStapleOnions, getString(R.string.grocery_staple_onions));
        wireQuickStapleChip(binding.chipStapleCoriander, getString(R.string.grocery_staple_coriander));
        wireQuickStapleChip(binding.chipStapleCurd, getString(R.string.grocery_staple_curd));
        wireQuickStapleChip(binding.chipStapleEggs, getString(R.string.grocery_staple_eggs));
        binding.rvGroceryList.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                updateStickyAisleHeader();
            }
        });
        binding.btnClearAll.setOnClickListener(v -> clearAllItems());
        binding.btnCheckPantry.setOnClickListener(v -> checkPantryItems());
        binding.btnManagePantry.setOnClickListener(v -> showManagePantryDialog());
        // Also fires when view state restores the checked chip after recreation.
        binding.chipGroupCategoryFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            selectedCategory = categoryForChip(group.getCheckedChipId());
            applySortAndSubmitList();
        });

        observeGroceryItems();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_SORT_MODE, currentSortMode);
        if (pendingReceiptCameraUri != null) {
            outState.putString("PENDING_CAMERA_URI", pendingReceiptCameraUri.toString());
        }
        if (pendingReceiptCameraFile != null) {
            outState.putString("PENDING_CAMERA_FILE", pendingReceiptCameraFile.getAbsolutePath());
        }
    }

    private void wireQuickStapleChip(com.google.android.material.chip.Chip chip, String label) {
        chip.setOnClickListener(v -> {
            if (!chip.isEnabled()) return;
            chip.setEnabled(false);
            diskExecutor.execute(() -> {
            try {
                GroceryRepository.AddResult result = new GroceryRepository(db)
                        .addOrMerge(label, getString(R.string.source_manual_add));
                if (result.changedCount() == 0) {
                    runOnUiThread(() -> Toast.makeText(this,
                            R.string.toast_item_already_in_list, Toast.LENGTH_SHORT).show());
                } else if (result.mergedCount > 0) {
                    runOnUiThread(() -> Toast.makeText(this,
                            R.string.toast_grocery_item_merged, Toast.LENGTH_SHORT).show());
            } } finally { runOnUiThread(() -> chip.setEnabled(true)); }
            });
            UiPolishHelper.performGentleHaptic(v);
        });
    }

    private void onAisleOrderChanged() {
        aisleOrder = GroceryMergeAndAisleHelper.loadAisleOrder(this);
        applySortAndSubmitList();
    }

    private String getLocalizedAisleCategory(String category) {
        return GroceryToolsDialogHelper.localizedAisleLabel(this, category);
    }

    private void updateStickyAisleHeader() {
        RecyclerView.LayoutManager lm = binding.rvGroceryList.getLayoutManager();
        if (!(lm instanceof LinearLayoutManager)) {
            binding.txtStickyAisleHeader.setVisibility(View.GONE);
            return;
        }
        int first = ((LinearLayoutManager) lm).findFirstVisibleItemPosition();
        List<GroceryGroupingHelper.Row> rows = groceryAdapter.getCurrentList();
        if (first >= 0 && first < rows.size() && currentSortMode == SORT_CATEGORY) {
            GroceryGroupingHelper.Row row = rows.get(first);
            String rawHeader = row.heading != null
                    ? row.heading
                    : (row.item != null ? GroceryGroupingHelper.classifyAisleCategory(row.item.getName()) : "");
            String localizedHeader = getLocalizedAisleCategory(rawHeader);
            if (!localizedHeader.trim().isEmpty()) {
                binding.txtStickyAisleHeader.setText(localizedHeader.trim());
                binding.txtStickyAisleHeader.setVisibility(View.VISIBLE);
                return;
            }
        }
        binding.txtStickyAisleHeader.setVisibility(View.GONE);
    }

    private void deleteGroceryItemWithUndo(GroceryItemEntity item) {
        diskExecutor.execute(() -> db.groceryDao().deleteGroceryItem(item));
        Snackbar snackbar = UiPolishHelper.showAnchoredSnackbar(
                binding.getRoot(),
                null,
                getString(R.string.toast_grocery_item_removed, item.getName()),
                Snackbar.LENGTH_LONG
        );
        snackbar.setAction(R.string.action_undo, v ->
                diskExecutor.execute(() -> db.groceryDao().insertGroceryItem(item)));
        snackbar.show();
    }

    private void observeGroceryItems() {
        db.groceryDao().getAllGroceryItems().observe(this, items -> {
            currentGroceryItems = items != null ? items : new ArrayList<>();
            applySortAndSubmitList();

            int total = currentGroceryItems.size();
            int purchased = GroceryGroupingHelper.countPurchased(currentGroceryItems);

            String progressText = getResources().getQuantityString(
                    R.plurals.grocery_progress_count_plurals, total, purchased, total);
            binding.tvProgressCount.setText(progressText);
            binding.tvProgressCount.setContentDescription(
                    getString(R.string.desc_grocery_progress, progressText));
            if (total == 0) {
                binding.pbGroceryProgress.setVisibility(View.GONE);
                binding.pbGroceryProgress.setMax(1);
                binding.pbGroceryProgress.setProgressCompat(0, false);
            } else {
                binding.pbGroceryProgress.setVisibility(View.VISIBLE);
                binding.pbGroceryProgress.setMax(total);
                binding.pbGroceryProgress.setProgressCompat(purchased, true);
            }
            boolean allDone = total > 0 && purchased == total;
            binding.pbGroceryProgress.setIndicatorColor(allDone
                    ? androidx.core.content.ContextCompat.getColor(this, R.color.success)
                    : ThemeHelper.resolveColorAttr(this, R.attr.kitchenPrimary));
            binding.tvGroceryAllDoneBanner.setVisibility(allDone ? View.VISIBLE : View.GONE);
        });
    }


    private void showSortMenu(View anchor) {
        PopupMenu popup = DialogUi.popupMenu(this, anchor);
        Menu menu = popup.getMenu();
        menu.add(0, SORT_DEFAULT, 0, R.string.sort_grocery_default);
        menu.add(0, SORT_AZ, 1, R.string.sort_az);
        menu.add(0, SORT_CATEGORY, 2, R.string.sort_grocery_category);
        menu.setGroupCheckable(0, true, true);
        MenuItem selectedItem = menu.findItem(currentSortMode);
        if (selectedItem == null) {
            selectedItem = menu.findItem(SORT_DEFAULT);
        }
        if (selectedItem != null) {
            selectedItem.setChecked(true);
        }
        popup.setOnMenuItemClickListener(item -> {
            currentSortMode = item.getItemId();
            getPreferences(MODE_PRIVATE).edit().putInt(STATE_SORT_MODE, currentSortMode).apply();
            item.setChecked(true);
            updateSortDescription();
            applySortAndSubmitList();
            AccessibilityUtils.announce(binding.getRoot(), getString(
                    R.string.announce_sort_changed, getString(sortLabelRes(currentSortMode))));
            return true;
        });
        popup.show();
    }

    private int sortLabelRes(int sortMode) {
        if (sortMode == SORT_CATEGORY) return R.string.sort_grocery_category;
        return sortMode == SORT_AZ ? R.string.sort_az : R.string.sort_grocery_default;
    }

    private void updateSortDescription() {
        binding.btnSortGrocery.setContentDescription(getString(
                R.string.desc_sort_grocery_current, getString(sortLabelRes(currentSortMode))));
    }

    private void applySortAndSubmitList() {
        List<GroceryItemEntity> visible =
                GroceryGroupingHelper.filterByCategory(currentGroceryItems, selectedCategory);
        boolean listEmpty = currentGroceryItems.isEmpty();
        binding.scrollCategoryFilter.setVisibility(listEmpty ? View.GONE : View.VISIBLE);
        binding.layoutGroceryEmpty.setVisibility(listEmpty ? View.VISIBLE : View.GONE);
        binding.tvGroceryFilterEmpty.setVisibility(
                !listEmpty && visible.isEmpty() ? View.VISIBLE : View.GONE);
        binding.rvGroceryList.setVisibility(visible.isEmpty() ? View.GONE : View.VISIBLE);
        groceryAdapter.submitList(
                GroceryGroupingHelper.displayRows(visible, currentSortMode, aisleOrder),
                this::updateStickyAisleHeader);
    }

    private static String categoryForChip(int chipId) {
        if (chipId == R.id.chipFilterProduce) return "Produce";
        if (chipId == R.id.chipFilterDairy) return "Dairy";
        if (chipId == R.id.chipFilterSpices) return "Spices";
        if (chipId == R.id.chipFilterGrains) return "Grains & Pulses";
        if (chipId == R.id.chipFilterGeneral) return "General";
        return null;
    }

    static List<GroceryItemEntity> sortGroceryItems(List<GroceryItemEntity> items, int sortMode) {
        return GroceryGroupingHelper.sortGroceryItems(items, sortMode);
    }

    private List<GroceryItemEntity> sortWithAisleOrder(List<GroceryItemEntity> items, int sortMode) {
        return GroceryGroupingHelper.sortGroceryItems(items, sortMode, aisleOrder);
    }

    private void addManualGroceryItem() {
        String name = binding.etAddGroceryItem.getText() != null
                ? binding.etAddGroceryItem.getText().toString().trim()
                : "";
        if (name.isEmpty()) {
            Toast.makeText(this, R.string.toast_enter_item_name, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!groceryAddInFlight.compareAndSet(false, true)) return;
        binding.etAddGroceryItem.setText("");

        diskExecutor.execute(() -> {
            try {
            GroceryRepository.AddResult result = new GroceryRepository(db)
                    .addOrMerge(name, getString(R.string.source_manual_add));
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (result.changedCount() == 0) {
                    Toast.makeText(GroceryListActivity.this,
                            R.string.toast_item_already_in_list, Toast.LENGTH_SHORT).show();
                    return;
                }
                binding.etAddGroceryItem.setText("");
                Toast.makeText(GroceryListActivity.this,
                        result.mergedCount > 0
                                ? R.string.toast_grocery_item_merged
                                : R.string.toast_item_added,
                        Toast.LENGTH_SHORT).show();
            });
            } finally { groceryAddInFlight.set(false); }
        });
    }

    private void confirmClearPurchasedItems() {
        if (GroceryGroupingHelper.countPurchased(currentGroceryItems) == 0) {
            clearPurchasedItems(false);
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.desc_clear_purchased)
                .setMessage(R.string.dialog_clear_purchased_message)
                .setPositiveButton(R.string.action_clear_and_add_to_pantry,
                        (dialog, which) -> clearPurchasedItems(true))
                .setNegativeButton(R.string.action_clear_only,
                        (dialog, which) -> clearPurchasedItems(false))
                .setNeutralButton(R.string.action_cancel, null)
                .show();
    }

    private void clearPurchasedItems(boolean addToPantry) {
        diskExecutor.execute(() -> {
            ClearedPurchases cleared = clearPurchased(db, addToPantry);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (cleared.groceryItems.isEmpty()) {
                    Toast.makeText(GroceryListActivity.this, R.string.toast_cleared_purchased, Toast.LENGTH_SHORT).show();
                    return;
                }
                int added = cleared.pantryItems.size();
                String message;
                if (!addToPantry) {
                    message = getString(R.string.toast_cleared_purchased);
                } else if (added == 0) {
                    message = getString(R.string.toast_cleared_purchased_already_in_pantry);
                } else {
                    message = getResources().getQuantityString(
                            R.plurals.toast_cleared_purchased_to_pantry_plurals, added, added);
                }
                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG)
                        .setAction(R.string.action_undo, v ->
                                diskExecutor.execute(() -> undoClearPurchased(db, cleared)))
                        .show();
            });
        });
    }

    /** What one clear removed from the grocery list and added to the pantry, so it can be undone. */
    static final class ClearedPurchases {
        final List<GroceryItemEntity> groceryItems;
        final List<PantryItemEntity> pantryItems;

        ClearedPurchases(List<GroceryItemEntity> groceryItems, List<PantryItemEntity> pantryItems) {
            this.groceryItems = groceryItems;
            this.pantryItems = pantryItems;
        }
    }

    /** Clears purchased items, first adding those the pantry lacks when asked. Runs on the disk executor. */
    static ClearedPurchases clearPurchased(AppDatabase db, boolean addToPantry) {
        return db.runInTransaction(() -> {
            List<GroceryItemEntity> purchased =
                    snapshotPurchasedItems(db.groceryDao().getAllGroceryItemsList());
            List<PantryItemEntity> added = addToPantry
                    ? GroceryGroupingHelper.newPantryItemsFor(
                            purchased, db.pantryDao().getAllPantryItemsList())
                    : new ArrayList<>();
            for (PantryItemEntity item : added) {
                item.setId((int) db.pantryDao().insertPantryItem(item));
            }
            if (!purchased.isEmpty()) {
                db.groceryDao().deletePurchasedItems();
            }
            return new ClearedPurchases(purchased, added);
        });
    }

    /** Restores the cleared groceries and removes only the pantry rows that clear added. */
    static void undoClearPurchased(AppDatabase db, ClearedPurchases cleared) {
        db.runInTransaction(() -> {
            db.groceryDao().insertGroceryItems(cleared.groceryItems);
            for (PantryItemEntity item : cleared.pantryItems) {
                db.pantryDao().deletePantryItem(item);
            }
        });
    }

    /** Issue #223: Removes pantry items whose expiry day has passed, with Undo. */
    private void clearExpiredPantryItems() {
        diskExecutor.execute(() -> {
            long now = System.currentTimeMillis();
            List<PantryItemEntity> expiredItems = db.pantryDao().getExpiredItems(PantryExpiryUtil.startOfDayMillis(now));
            if (!expiredItems.isEmpty()) {
                db.pantryDao().deleteExpiredItems(PantryExpiryUtil.startOfDayMillis(now));
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (expiredItems.isEmpty()) {
                    Toast.makeText(this, R.string.toast_no_expired_pantry_items, Toast.LENGTH_SHORT).show();
                    return;
                }
                int count = expiredItems.size();
                Snackbar.make(
                        binding.getRoot(),
                        getResources().getQuantityString(
                                R.plurals.toast_cleared_expired_pantry_plurals, count, count),
                        Snackbar.LENGTH_LONG
                )
                        .setAction(R.string.action_undo, v ->
                                diskExecutor.execute(() -> {
                                    db.pantryDao().insertPantryItems(expiredItems);
                                    onPantryExpiryChanged();
                                }))
                        .show();
            });
        });
    }

    static List<GroceryItemEntity> snapshotPurchasedItems(List<GroceryItemEntity> items) {
        return GroceryGroupingHelper.snapshotPurchasedItems(items);
    }

    private void clearAllItems() {
        if (currentGroceryItems.isEmpty()) return;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_clear_grocery_title)
                .setMessage(R.string.dialog_clear_grocery_message)
                .setPositiveButton(R.string.action_clear_all, (dialog, which) -> diskExecutor.execute(() -> {
                    db.groceryDao().deleteAllGroceryItems();
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            Toast.makeText(GroceryListActivity.this, R.string.toast_shopping_list_cleared, Toast.LENGTH_SHORT).show();
                        }
                    });
                }))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void checkPantryItems() {
        diskExecutor.execute(() -> {
            List<PantryItemEntity> pantryItems = db.pantryDao().getAvailablePantryItemsList();
            if (pantryItems.isEmpty()) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.toast_no_pantry_items, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            List<Integer> matchedIds = GroceryGroupingHelper.pantryMatchIds(
                    db.groceryDao().getUnpurchasedItems(), pantryItems);
            for (int matchedId : matchedIds) {
                db.groceryDao().updatePurchasedStatus(matchedId, true);
            }
            int matched = matchedIds.size();

            final int count = matched;
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    String msg = getResources().getQuantityString(
                            R.plurals.toast_matched_pantry_plurals, count, count);
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private String buildGroceryListBody() {
        return RecipeScalerUtil.formatGroceryShareBody(
                GroceryGroupingHelper.unpurchasedNames(
                        sortWithAisleOrder(currentGroceryItems, currentSortMode)),
                getString(R.string.title_grocery_list),
                getString(R.string.share_footer)
        );
    }

    static String formatGroceryShareJson(List<GroceryItemEntity> items, int sortMode) {
        List<String> names = GroceryGroupingHelper.unpurchasedNames(
                sortGroceryItems(items, sortMode));
        JSONArray jsonArray = new JSONArray();
        for (String name : names) {
            if (name != null) {
                String trimmed = name.trim();
                if (!trimmed.isEmpty()) {
                    jsonArray.put(trimmed);
                }
            }
        }
        if (jsonArray.length() == 0) {
            return "";
        }
        try {
            return jsonArray.toString(2);
        } catch (JSONException e) {
            return jsonArray.toString();
        }
    }

    private void copyGroceryList() {
        String body = buildGroceryListBody();
        if (body.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        ClipboardManager clipboard =
                (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Toast.makeText(this, R.string.toast_grocery_copy_failed, Toast.LENGTH_SHORT).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText(
                getString(R.string.title_grocery_list), body));
        Toast.makeText(this, R.string.toast_grocery_copied, Toast.LENGTH_SHORT).show();
    }

    private void shareGroceryList() {
        if (GroceryGroupingHelper.unpurchasedNames(
                sortWithAisleOrder(currentGroceryItems, currentSortMode)).isEmpty()) {
            Toast.makeText(this, R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        String[] options = new String[]{
                getString(R.string.option_share_plain_text),
                getString(R.string.option_share_json)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_share_grocery_title)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        shareGroceryListAsPlainText();
                    } else if (which == 1) {
                        shareGroceryListAsJson();
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void shareGroceryListAsPlainText() {
        String body = buildGroceryListBody();
        if (body.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType(MIME_TEXT_PLAIN);
        shareIntent.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_grocery_chooser)));
    }

    private void shareGroceryListAsJson() {
        String json = formatGroceryShareJson(currentGroceryItems, currentSortMode);
        if (json.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_unpurchased_grocery, Toast.LENGTH_SHORT).show();
            return;
        }
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType(MIME_TEXT_PLAIN);
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, getString(R.string.title_grocery_list));
        shareIntent.putExtra(Intent.EXTRA_TEXT, json);
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_grocery_chooser)));
    }

    private EditText stockField(LinearLayout form, int label, String value) {
        TextInputLayout field = new TextInputLayout(this);
        field.setHint(getString(label));
        TextInputEditText input = new TextInputEditText(field.getContext());
        input.setSingleLine(true);
        input.setText(value);
        field.addView(input);
        form.addView(field);
        return input;
    }

    private void editPantryStock(PantryItemEntity item, Runnable refresh) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad, pad, 0);
        String original = item.getQuantity();
        EditText quantity = stockField(form, R.string.pantry_stock_quantity,
                GroceryGroupingHelper.PANTRY_IN_STOCK.equals(original) ? "" : original);
        EditText threshold = stockField(form, R.string.pantry_stock_threshold,
                stockAlerts.threshold(item.getId()));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(item.getName())
                .setMessage(R.string.pantry_stock_help)
                .setView(scroll)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_save, null)
                .show();
        View save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        save.setOnClickListener(v -> {
            String amount = quantity.getText().toString().trim();
            String limit = threshold.getText().toString().trim();
            boolean changeAmount = PantryStock.changesQuantity(original, amount);
            if (changeAmount && PantryStock.parseQuantity(amount) == null) {
                quantity.setError(getString(R.string.pantry_stock_quantity));
                return;
            }
            if (!limit.isEmpty() && PantryStock.parseLimit(limit) == null) {
                threshold.setError(getString(R.string.pantry_stock_threshold));
                return;
            }
            save.setEnabled(false);
            diskExecutor.execute(() -> {
                if (changeAmount) db.pantryDao().updateQuantity(item.getId(), amount);
                PantryItemEntity current = db.pantryDao().findPantryItem(item.getId());
                runOnUiThread(() -> {
                    if (current != null) {
                        stockAlerts.setThreshold(current.getId(), limit);
                        stockAlerts.check(current);
                    }
                    if (isFinishing() || isDestroyed()) return;
                    dialog.dismiss();
                    refresh.run();
                    if (current != null && !limit.isEmpty()) requestNotificationPermissionIfNeeded();
                });
            });
        });
    }

    private void showManagePantryDialog() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (16 * density);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText etPantryName = DialogUi.input(this, "", null, android.text.InputType.TYPE_CLASS_TEXT);
        etPantryName.setHint(R.string.hint_pantry_item);
        etPantryName.setSingleLine(true);
        etPantryName.setImeOptions(EditorInfo.IME_ACTION_DONE);
        LinearLayout.LayoutParams etParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        etPantryName.setLayoutParams(etParams);

        MaterialButton btnAdd = new MaterialButton(this);
        btnAdd.setText(R.string.action_add);
        btnAdd.setContentDescription(getString(R.string.desc_add_pantry_item));
        btnAdd.setMinHeight((int) (48 * density));

        inputRow.addView(etPantryName);
        inputRow.addView(btnAdd);
        root.addView(inputRow);

        Long[] selectedExpiryMillis = new Long[1];
        LinearLayout expiryRow = new LinearLayout(this);
        expiryRow.setOrientation(LinearLayout.HORIZONTAL);
        MaterialButton btnExpiryDate = new MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonTonalStyle);
        btnExpiryDate.setText(R.string.pantry_expiry_date_optional);
        btnExpiryDate.setMinHeight((int) (44 * density));
        btnExpiryDate.setCornerRadius((int) (12 * density));
        btnExpiryDate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ThemeHelper.resolveColorAttr(this, R.attr.kitchenSurfaceTonal)));
        btnExpiryDate.setTextColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextMain));
        btnExpiryDate.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialButton btnClearExpiry = new MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonTonalStyle);
        btnClearExpiry.setText(R.string.pantry_expiry_clear_date);
        btnClearExpiry.setMinHeight((int) (44 * density));
        btnClearExpiry.setCornerRadius((int) (12 * density));
        btnClearExpiry.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ThemeHelper.resolveColorAttr(this, R.attr.kitchenSurfaceTonal)));
        btnClearExpiry.setTextColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenTextMain));
        btnClearExpiry.setVisibility(View.GONE);
        Runnable updateExpiryButtons = () -> {
            if (selectedExpiryMillis[0] == null) {
                btnExpiryDate.setText(R.string.pantry_expiry_date_optional);
                btnClearExpiry.setVisibility(View.GONE);
            } else {
                btnExpiryDate.setText(getString(R.string.pantry_expiry_date_format,
                        DateFormat.getDateInstance(DateFormat.MEDIUM, LanguageHelper.effectiveLocale(this))
                                .format(new Date(selectedExpiryMillis[0]))));
                btnClearExpiry.setVisibility(View.VISIBLE);
            }
        };
        btnExpiryDate.setOnClickListener(v -> showExpiryDatePicker(selectedExpiryMillis[0], picked -> {
            selectedExpiryMillis[0] = picked;
            updateExpiryButtons.run();
        }));
        btnClearExpiry.setOnClickListener(v -> {
            selectedExpiryMillis[0] = null;
            updateExpiryButtons.run();
        });
        expiryRow.addView(btnExpiryDate);
        expiryRow.addView(btnClearExpiry);
        root.addView(expiryRow);

        // One-tap dates for common cases; the calendar above still sets any other date.
        String[] presets = {"3_days", "1_week", "1_month"};
        int[] presetLabels = {R.string.pantry_expiry_preset_3_days,
                R.string.pantry_expiry_preset_1_week, R.string.pantry_expiry_preset_1_month};
        ChipGroup presetGroup = new ChipGroup(this);
        for (int i = 0; i < presets.length; i++) {
            String preset = presets[i];
            Chip chip = new Chip(this);
            chip.setText(presetLabels[i]);
            chip.setContentDescription(
                    getString(R.string.desc_pantry_expiry_preset, getString(presetLabels[i])));
            chip.setOnClickListener(v -> {
                selectedExpiryMillis[0] = PantryExpiryUtil.getPresetExpiryMillis(
                        System.currentTimeMillis(), preset);
                updateExpiryButtons.run();
            });
            presetGroup.addView(chip);
        }
        root.addView(presetGroup);

        TextView txtHelp = new TextView(this);
        txtHelp.setText(R.string.pantry_dialog_hint);
        txtHelp.setTextSize(12f);
        txtHelp.setPadding(0, pad / 2, 0, 0);
        root.addView(txtHelp);

        TextView txtExpiryHelp = new TextView(this);
        txtExpiryHelp.setText(R.string.pantry_expiry_dialog_hint);
        txtExpiryHelp.setTextSize(12f);
        txtExpiryHelp.setPadding(0, 0, 0, pad / 2);
        root.addView(txtExpiryHelp);

        Runnable[] refreshRef = new Runnable[1];
        // Last removed pantry item, kept so the inline Undo row can restore it (with its expiry date).
        PantryItemEntity[] lastRemoved = new PantryItemEntity[1];

        LinearLayout undoRow = new LinearLayout(this);
        undoRow.setOrientation(LinearLayout.HORIZONTAL);
        undoRow.setGravity(Gravity.CENTER_VERTICAL);
        undoRow.setVisibility(View.GONE);
        TextView txtUndo = new TextView(this);
        txtUndo.setTextSize(14f);
        txtUndo.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialButton btnUndo = new MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnUndo.setText(R.string.action_undo);
        btnUndo.setMinHeight((int) (48 * density));
        btnUndo.setOnClickListener(v -> {
            PantryItemEntity restored = lastRemoved[0];
            if (restored == null) return;
            lastRemoved[0] = null;
            undoRow.setVisibility(View.GONE);
            diskExecutor.execute(() -> {
                db.pantryDao().insertPantryItem(restored);
                if (restored.getExpiryDateMillis() != null) onPantryExpiryChanged();
                refreshRef[0].run();
            });
        });
        undoRow.addView(txtUndo);
        undoRow.addView(btnUndo);
        root.addView(undoRow);

        ScrollView scrollView = new ScrollView(this);
        // The weight lets the list shrink on short screens, so the buttons below keep their full height.
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (260 * density),
                1f
        );
        scrollView.setLayoutParams(scrollParams);

        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer);
        root.addView(scrollView);

        refreshRef[0] = () -> diskExecutor.execute(() -> {
            List<PantryItemEntity> items = db.pantryDao().getAvailablePantryItemsList();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                listContainer.removeAllViews();
                if (items.isEmpty()) {
                    TextView empty = new TextView(this);
                    empty.setText(R.string.pantry_empty_hint);
                    listContainer.addView(empty);
                } else {
                    for (PantryItemEntity item : items) {
                        LinearLayout row = new LinearLayout(this);
                        row.setOrientation(LinearLayout.VERTICAL);

                        LinearLayout nameRow = new LinearLayout(this);
                        nameRow.setOrientation(LinearLayout.HORIZONTAL);
                        TextView name = new TextView(this);
                        name.setText(getString(R.string.bullet_item_format, item.getName()));
                        name.setTextSize(15f);
                        name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                        MaterialButton btnRemove = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                        btnRemove.setText(R.string.action_remove);
                        btnRemove.setContentDescription(
                                getString(R.string.desc_remove_pantry_item, item.getName()));
                        btnRemove.setMinHeight((int) (48 * density));
                        btnRemove.setOnClickListener(v -> diskExecutor.execute(() -> {
                            PantryItemEntity removed = GroceryGroupingHelper.copyPantryItem(item);
                            db.pantryDao().deletePantryItem(item);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed() || !root.isAttachedToWindow()) {
                                    stockAlerts.forget(removed.getId());
                                    return;
                                }
                                if (lastRemoved[0] != null) stockAlerts.forget(lastRemoved[0].getId());
                                stockAlerts.cancel(removed.getId());
                                lastRemoved[0] = removed;
                                txtUndo.setText(getString(R.string.pantry_item_removed, removed.getName()));
                                undoRow.setVisibility(View.VISIBLE);
                            });
                            if (refreshRef[0] != null) refreshRef[0].run();
                        }));
                        nameRow.addView(name);
                        nameRow.addView(btnRemove);
                        row.addView(nameRow);

                        stockAlerts.check(item);
                        String limit = stockAlerts.threshold(item.getId());
                        if (PantryStock.isLow(item.getQuantity(), limit)) {
                            Chip badge = new Chip(this);
                            badge.setText(R.string.pantry_stock_low);
                            badge.setClickable(false);
                            badge.setCheckable(false);
                            row.addView(badge);
                        }
                        MaterialButton stock = new MaterialButton(this, null,
                                com.google.android.material.R.attr.materialButtonOutlinedStyle);
                        String stockLabel = limit.isEmpty() ? getString(R.string.pantry_stock_edit)
                                : getString(R.string.pantry_stock_values, item.getQuantity(), limit);
                        stock.setText(stockLabel);
                        stock.setContentDescription(getString(
                                R.string.desc_edit_pantry_stock, item.getName()) + ". " + stockLabel);
                        stock.setOnClickListener(v -> editPantryStock(item, refreshRef[0]));
                        row.addView(stock);
                        TextView expiryLabel = new TextView(this);
                        expiryLabel.setTextSize(13f);
                        expiryLabel.setPadding(0, 0, 0, (int) (4 * density));
                        if (item.getExpiryDateMillis() == null) {
                            expiryLabel.setText(R.string.pantry_expiry_date_optional);
                        } else {
                            int formatRes = PantryExpiryUtil.isExpired(
                                    item, System.currentTimeMillis())
                                    ? R.string.pantry_expiry_expired_format
                                    : R.string.pantry_expiry_date_format;
                            expiryLabel.setText(getString(formatRes,
                                    DateFormat.getDateInstance(DateFormat.MEDIUM, LanguageHelper.effectiveLocale(this))
                                            .format(new Date(item.getExpiryDateMillis()))));
                        }
                        row.addView(expiryLabel);

                        LinearLayout expiryItemRow = new LinearLayout(this);
                        expiryItemRow.setOrientation(LinearLayout.HORIZONTAL);
                        expiryItemRow.setGravity(Gravity.CENTER_VERTICAL);
                        MaterialButton btnSetExpiry = new MaterialButton(this, null,
                                com.google.android.material.R.attr.materialButtonOutlinedStyle);
                        btnSetExpiry.setText(R.string.pantry_expiry_set_date);
                        btnSetExpiry.setContentDescription(
                                getString(R.string.desc_set_pantry_expiry, item.getName()));
                        btnSetExpiry.setMinHeight((int) (44 * density));
                        LinearLayout.LayoutParams setLp = new LinearLayout.LayoutParams(
                                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                        btnSetExpiry.setLayoutParams(setLp);
                        btnSetExpiry.setOnClickListener(v -> showExpiryDatePicker(
                                item.getExpiryDateMillis(), picked -> diskExecutor.execute(() -> {
                                    item.setExpiryDateMillis(picked);
                                    db.pantryDao().updatePantryItem(item);
                                    runOnUiThread(() -> {
                                        if (refreshRef[0] != null) refreshRef[0].run();
                                    });
                                    onPantryExpiryChanged();
                                })));
                        expiryItemRow.addView(btnSetExpiry);
                        if (item.getExpiryDateMillis() != null) {
                            MaterialButton btnClearItemExpiry = new MaterialButton(this, null,
                                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
                            btnClearItemExpiry.setText(R.string.pantry_expiry_clear_date);
                            btnClearItemExpiry.setContentDescription(getString(
                                    R.string.desc_clear_pantry_expiry, item.getName()));
                            btnClearItemExpiry.setMinHeight((int) (44 * density));
                            LinearLayout.LayoutParams clrLp = new LinearLayout.LayoutParams(
                                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                            clrLp.setMarginStart((int) (8 * density));
                            btnClearItemExpiry.setLayoutParams(clrLp);
                            btnClearItemExpiry.setOnClickListener(v -> diskExecutor.execute(() -> {
                                item.setExpiryDateMillis(null);
                                db.pantryDao().updatePantryItem(item);
                                runOnUiThread(() -> {
                                    if (refreshRef[0] != null) refreshRef[0].run();
                                });
                            }));
                            expiryItemRow.addView(btnClearItemExpiry);
                        }
                        row.addView(expiryItemRow);
                        listContainer.addView(row);
                    }
                }
            });
        });

        java.util.concurrent.atomic.AtomicBoolean pantryAddInFlight =
                new java.util.concurrent.atomic.AtomicBoolean();
        Runnable addAction = () -> {
            String itemName = etPantryName.getText() != null ? etPantryName.getText().toString().trim() : "";
            if (itemName.isEmpty()) return;
            if (!pantryAddInFlight.compareAndSet(false, true)) return;
            etPantryName.setText("");
            diskExecutor.execute(() -> {
                try {
                    Long expiryMillis = selectedExpiryMillis[0];
                    boolean added = db.pantryDao().insertPantryItemIfAbsent(
                            new PantryItemEntity(itemName, GroceryGroupingHelper.PANTRY_IN_STOCK, expiryMillis));
                    if (added && expiryMillis != null) onPantryExpiryChanged();
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            if (!added) {
                                etPantryName.setText(itemName);
                                Toast.makeText(this, R.string.toast_pantry_already_exists, Toast.LENGTH_SHORT).show();
                                return;
                            }
                            selectedExpiryMillis[0] = null;
                            updateExpiryButtons.run();
                            refreshRef[0].run();
                        }
                    });
                } finally {
                    pantryAddInFlight.set(false);
                }
            });
        };

        btnAdd.setOnClickListener(v -> addAction.run());
        etPantryName.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                addAction.run();
                return true;
            }
            return false;
        });

        LinearLayout toolsRow = new LinearLayout(this);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setGravity(Gravity.CENTER_VERTICAL);
        toolsRow.setPadding(0, (int) (8 * density), 0, 0);
        MaterialButton btnWhatCanICook = new MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonTonalStyle);
        btnWhatCanICook.setText(R.string.action_what_can_i_cook);
        btnWhatCanICook.setMinHeight((int) (44 * density));
        btnWhatCanICook.setCornerRadius((int) (12 * density));
        btnWhatCanICook.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                ThemeHelper.resolveColorAttr(this, R.attr.kitchenPrimaryContainer)));
        btnWhatCanICook.setTextColor(ThemeHelper.resolveColorAttr(this, R.attr.kitchenOnPrimaryContainer));
        btnWhatCanICook.setSingleLine(true);
        btnWhatCanICook.setMaxLines(1);
        btnWhatCanICook.setPadding((int) (8 * density), 0, (int) (8 * density), 0);
        btnWhatCanICook.setEllipsize(android.text.TextUtils.TruncateAt.END);
        btnWhatCanICook.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        btnWhatCanICook.setOnClickListener(v -> showPantryRecipeSuggestionsDialog());
        toolsRow.addView(btnWhatCanICook);
        root.addView(toolsRow);

        refreshRef[0].run();

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.dialog_manage_pantry_title)
                .setOnDismissListener(d -> {
                    if (lastRemoved[0] != null) stockAlerts.forget(lastRemoved[0].getId());
                })
                .setView(root)
                .setPositiveButton(R.string.action_check_pantry, (d, w) -> checkPantryItems())
                .setNegativeButton(R.string.action_close, null)
                .show();
    }

    /** Parses pasted, photo scanned, PDF, or QR receipt text and adds selected items to pantry. */
    private void showImportBillToPantryDialog(Runnable onAdded) {
        pendingBillAddedCallback = onAdded;
        pendingAddPageMode = false;
        stitchedBillItems = null;
        ReceiptScannerDialogHelper.showEntryDialog(
                this, null, null, null, null, false, db, diskExecutor, buildScanActions(onAdded));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingReceiptShareIntent(intent);
    }

    @Override
    protected void onDestroy() {
        cancelReceiptOcr();
        super.onDestroy();
    }

    private void cancelReceiptOcr() {
        if (receiptOcrCancelToken != null) {
            receiptOcrCancelToken.set(true);
        }
        if (receiptOcrFuture != null) {
            receiptOcrFuture.cancel(true);
            receiptOcrFuture = null;
        }
    }

    private void handleIncomingReceiptShareIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String mime = SharedIntentValidator.normalizeMime(intent.getType());
        if (!SharedIntentValidator.isGroceryShareMime(mime)) {
            Toast.makeText(this, R.string.toast_shared_content_rejected,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        android.net.Uri sharedUri;
        try {
            sharedUri = androidx.core.content.IntentCompat.getParcelableExtra(
                    intent, Intent.EXTRA_STREAM, android.net.Uri.class);
        } catch (Exception e) {
            Toast.makeText(this, R.string.toast_shared_content_rejected,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (sharedUri == null
                || !SharedIntentValidator.isAllowedStreamScheme(sharedUri.getScheme())
                || !SharedIntentValidator.isSharedStreamSizeWithinLimit(
                        SharedIntentValidator.queryStreamSizeBytes(this, sharedUri))) {
            Toast.makeText(this, R.string.toast_shared_content_rejected,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        intent.setAction(Intent.ACTION_VIEW);
        pendingBillAddedCallback = () -> {};
        lastReceiptSourceUri = sharedUri;
        boolean isPdf = SharedIntentValidator.isPdfMime(mime);
        pendingReceiptIsPdf = isPdf;
        runReceiptOcrOnUri(sharedUri, isPdf, new ReceiptPhotoOcrHelper.ScanOptions(), pendingBillAddedCallback);
    }

    private ReceiptScannerDialogHelper.ScanActions buildScanActions(Runnable onAdded) {
        return new ReceiptScannerDialogHelper.ScanActions() {
            @Override
            public void onPickPhoto() {
                receiptPhotoPickerLauncher.launch(
                        new androidx.activity.result.PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                                .build());
            }

            @Override
            public void onPickMultiplePhotos() {
                pendingAddPageMode = false;
                stitchedBillItems = null;
                receiptBatchPhotoPickerLauncher.launch(
                        new androidx.activity.result.PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                                .build());
            }

            @Override
            public void onTakePhoto() {
                launchReceiptCamera();
            }

            @Override
            public void onPickPdf() {
                receiptPdfPickerLauncher.launch(new String[] {"application/pdf"});
            }

            @Override
            public void onAddPage() {
                pendingAddPageMode = true;
                receiptPhotoPickerLauncher.launch(
                        new androidx.activity.result.PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                                .build());
            }

            @Override
            public void onRescanWithOptions(ReceiptPhotoOcrHelper.ScanOptions options) {
                if (lastReceiptSourceUri != null) {
                    runReceiptOcrOnUri(lastReceiptSourceUri, pendingReceiptIsPdf, options, onAdded);
                }
            }

            @Override
            public void onPantryUpdated() {
                if (onAdded != null) onAdded.run();
                onPantryExpiryChanged();
            }
        };
    }

    private void launchReceiptCamera() {
        try {
            java.io.File dir = new java.io.File(getCacheDir(), "shared_bundles");
            if (!dir.exists() && !dir.mkdirs()) {
                Toast.makeText(this, R.string.bill_import_ocr_failed, Toast.LENGTH_SHORT).show();
                return;
            }
            cleanupPendingReceiptCameraFile();
            java.io.File photoFile = new java.io.File(
                    dir, "receipt_scan_" + System.currentTimeMillis() + ".jpg");
            pendingReceiptCameraFile = photoFile;
            pendingReceiptCameraUri = androidx.core.content.FileProvider.getUriForFile(
                    this, getPackageName() + ".fileprovider", photoFile);
            receiptCameraLauncher.launch(pendingReceiptCameraUri);
        } catch (Exception e) {
            AppLog.warn(TAG, "Failed launching receipt camera capture", e);
            Toast.makeText(this, R.string.bill_import_ocr_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void cleanupPendingReceiptCameraFile() {
        if (pendingReceiptCameraFile != null && pendingReceiptCameraFile.exists()) {
            // Keep camera file while user may rotate/crop; delete old file when new scan starts.
            if (lastReceiptSourceUri == null
                    || !pendingReceiptCameraFile.getName().equals(lastReceiptSourceUri.getLastPathSegment())) {
                //noinspection ResultOfMethodCallIgnored
                pendingReceiptCameraFile.delete();
            }
        }
    }

    private void runReceiptOcrOnUri(
            android.net.Uri uri,
            boolean isPdf,
            ReceiptPhotoOcrHelper.ScanOptions rawOptions,
            Runnable onAdded) {
        // A new scan supersedes any scan still queued or running.
        cancelReceiptOcr();
        java.util.concurrent.atomic.AtomicBoolean cancelToken =
                rawOptions != null && rawOptions.cancelled != null
                        ? rawOptions.cancelled : new java.util.concurrent.atomic.AtomicBoolean(false);
        receiptOcrCancelToken = cancelToken;
        ReceiptPhotoOcrHelper.ScanOptions options = new ReceiptPhotoOcrHelper.ScanOptions(
                rawOptions != null ? rawOptions.extraRotationDegrees : 0,
                rawOptions != null ? rawOptions.contrastPreset : ReceiptImageProcessorUtil.ContrastPreset.MEDIUM,
                rawOptions != null && rawOptions.removeShadows,
                rawOptions != null ? rawOptions.cropRect : null,
                cancelToken);

        androidx.appcompat.app.AlertDialog progressDlg =
                ReceiptScannerDialogHelper.showScanningProgressDialog(this, cancelToken);
        ReceiptScannerDialogHelper.ScanActions actions = buildScanActions(onAdded);
        ReceiptPhotoOcrHelper.Callback cb = new ReceiptPhotoOcrHelper.Callback() {
            @Override
            public void onTextRecognized(String rawText) {
                onScanCompleted(new ReceiptPhotoOcrHelper.OcrScanResult(rawText, 0, 0, false, null));
            }

            @Override
            public void onScanCompleted(ReceiptPhotoOcrHelper.OcrScanResult result) {
                runOnUiThread(() -> {
                    if (progressDlg.isShowing()) {
                        progressDlg.dismiss();
                    }
                    if (cancelToken.get() || isFinishing() || isDestroyed()) return;
                    List<BillTextParserUtil.ParsedBillItem> base =
                            pendingAddPageMode ? stitchedBillItems : null;
                    pendingAddPageMode = false;
                    List<BillTextParserUtil.ParsedBillItem> now = BillTextParserUtil.parseBillText(
                            result.text, false, ReceiptAdvancedParserUtil.loadLearnedAliases(GroceryListActivity.this));
                    stitchedBillItems = base != null
                            ? ReceiptAdvancedParserUtil.mergeMultiPhotoBillItems(base, now)
                            : now;
                    ReceiptScannerDialogHelper.handleOcrResult(
                            GroceryListActivity.this, result, base, db, diskExecutor, actions);
                });
            }

            @Override
            public void onError(Exception error) {
                runOnUiThread(() -> {
                    pendingAddPageMode = false;
                    stitchedBillItems = null;
                    cleanupPendingReceiptCameraFile();
                    if (progressDlg.isShowing()) {
                        progressDlg.dismiss();
                    }
                    if (!cancelToken.get() && !isFinishing() && !isDestroyed()) {
                        Toast.makeText(GroceryListActivity.this,
                                R.string.bill_import_ocr_failed, Toast.LENGTH_SHORT).show();
                        ReceiptScannerDialogHelper.showEntryDialog(
                                GroceryListActivity.this, null, null, null, null, true,
                                db, diskExecutor, actions);
                    }
                });
            }
        };
        receiptOcrFuture = isPdf
                ? ReceiptPhotoOcrHelper.recognizePdfFromUri(this, uri, options, diskExecutor, cb)
                : ReceiptPhotoOcrHelper.recognizeTextFromUri(this, uri, options, diskExecutor, cb);
    }

    /**
     * Batch multi receipt scan (item 25): reads the picked photos one after
     * another, merges their items, and opens one combined review. A photo
     * that cannot be read is counted and skipped; when none can be read
     * (including the FOSS build, whose OCR stub always errors) the entry
     * dialog returns once with the paste path. Cancelling the progress
     * dialog or leaving the screen stops the queue through the same token
     * and future the single scan uses.
     */
    private void runBatchReceiptOcr(List<android.net.Uri> uris, Runnable onAdded) {
        cancelReceiptOcr();
        java.util.concurrent.atomic.AtomicBoolean cancelToken =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        receiptOcrCancelToken = cancelToken;
        androidx.appcompat.app.AlertDialog progressDlg =
                ReceiptScannerDialogHelper.showScanningProgressDialog(this, cancelToken);
        ReceiptScannerDialogHelper.ScanActions actions = buildScanActions(onAdded);

        List<List<BillTextParserUtil.ParsedBillItem>> perPhotoItems = new ArrayList<>();
        StringBuilder combinedRaw = new StringBuilder();
        int[] index = {0};
        int[] photosRead = {0};
        int[] photosFailed = {0};
        android.graphics.Bitmap[] lastPreview = {null};
        String[] lastPreviewPath = {null};

        Runnable[] step = new Runnable[1];
        step[0] = () -> {
            if (cancelToken.get() || isFinishing() || isDestroyed()) {
                if (progressDlg.isShowing()) progressDlg.dismiss();
                return;
            }
            if (index[0] >= uris.size()) {
                if (progressDlg.isShowing()) progressDlg.dismiss();
                if (photosRead[0] == 0) {
                    Toast.makeText(this, R.string.bill_import_ocr_failed,
                            Toast.LENGTH_SHORT).show();
                    ReceiptScannerDialogHelper.showEntryDialog(
                            this, null, null, null, null, true, db, diskExecutor, actions);
                    return;
                }
                List<BillTextParserUtil.ParsedBillItem> combined =
                        ReceiptScannerDialogHelper.mergeBatchItems(perPhotoItems);
                stitchedBillItems = combined;
                ReceiptScannerDialogHelper.handleBatchOcrResults(
                        this, combined, combinedRaw.toString(), lastPreview[0],
                        lastPreviewPath[0], photosRead[0], photosFailed[0],
                        db, diskExecutor, actions);
                return;
            }
            android.net.Uri uri = uris.get(index[0]);
            lastReceiptSourceUri = uri;
            pendingReceiptIsPdf = false;
            ReceiptPhotoOcrHelper.ScanOptions options = new ReceiptPhotoOcrHelper.ScanOptions(
                    0, ReceiptImageProcessorUtil.ContrastPreset.MEDIUM, false, null, cancelToken);
            ReceiptPhotoOcrHelper.Callback cb = new ReceiptPhotoOcrHelper.Callback() {
                @Override
                public void onTextRecognized(String rawText) {
                    onScanCompleted(new ReceiptPhotoOcrHelper.OcrScanResult(
                            rawText, 0, 0, false, null));
                }

                @Override
                public void onScanCompleted(ReceiptPhotoOcrHelper.OcrScanResult result) {
                    runOnUiThread(() -> {
                        if (cancelToken.get() || isFinishing() || isDestroyed()) {
                            if (progressDlg.isShowing()) progressDlg.dismiss();
                            return;
                        }
                        photosRead[0]++;
                        perPhotoItems.add(BillTextParserUtil.parseBillText(
                                result.text, false,
                                ReceiptAdvancedParserUtil.loadLearnedAliases(
                                        GroceryListActivity.this)));
                        if (combinedRaw.length() > 0) combinedRaw.append("\n\n");
                        combinedRaw.append(result.text);
                        if (result.previewBitmap != null) {
                            lastPreview[0] = result.previewBitmap;
                            lastPreviewPath[0] = result.previewFilePath;
                        }
                        index[0]++;
                        step[0].run();
                    });
                }

                @Override
                public void onError(Exception error) {
                    runOnUiThread(() -> {
                        if (cancelToken.get() || isFinishing() || isDestroyed()) {
                            if (progressDlg.isShowing()) progressDlg.dismiss();
                            return;
                        }
                        photosFailed[0]++;
                        index[0]++;
                        step[0].run();
                    });
                }
            };
            receiptOcrFuture = ReceiptPhotoOcrHelper.recognizeTextFromUri(
                    this, uri, options, diskExecutor, cb);
        };
        step[0].run();
    }

    /** Reverse-matches pantry items and ad hoc leftovers with rich cards, filters, and audit. */
    private void showPantryRecipeSuggestionsDialog() {
        PantrySuggestionsDialogHelper.show(this, db, diskExecutor,
                new PantrySuggestionsDialogHelper.HostCallbacks() {
                    @Override
                    public void openRecipe(int recipeId, int initialServings) {
                        android.content.Intent intent = new android.content.Intent(
                                GroceryListActivity.this, RecipeDetailActivity.class);
                        intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipeId);
                        if (initialServings > 0) {
                            intent.putExtra(RecipeDetailActivity.EXTRA_INITIAL_SERVINGS, initialServings);
                        }
                        startActivity(intent);
                    }

                    @Override
                    public void launchVoiceInput(PantrySuggestionsDialogHelper.VoiceResultListener listener) {
                        pendingVoiceListener = listener;
                        try {
                            android.content.Intent intent = new android.content.Intent(
                                    android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                            intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                            intent.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,
                                    getString(R.string.pantry_pro_hint_leftovers));
                            voiceInputLauncher.launch(intent);
                        } catch (android.content.ActivityNotFoundException e) {
                            pendingVoiceListener = null;
                            Toast.makeText(GroceryListActivity.this,
                                    R.string.pantry_match_none_found, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
    }

    private void showExpiryDatePicker(Long currentMillis, java.util.function.Consumer<Long> onPicked) {
        Calendar calendar = Calendar.getInstance();
        if (currentMillis != null) calendar.setTimeInMillis(currentMillis);
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            Calendar picked = Calendar.getInstance();
            picked.set(year, month, dayOfMonth, 0, 0, 0);
            picked.set(Calendar.MILLISECOND, 0);
            onPicked.accept(picked.getTimeInMillis());
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** After an expiry date is set: keep the daily check scheduled and run one now. */
    private void onPantryExpiryChanged() {
        if (!ThemeHelper.isPantryExpiryNotificationsEnabled(this)) return;
        PantryExpiryNotifier.schedulePeriodicCheck(this);
        runOnUiThread(this::requestNotificationPermissionIfNeeded);
        diskExecutor.execute(() -> PantryExpiryNotifier.checkAndNotify(getApplicationContext()));
    }

    private void requestNotificationPermissionIfNeeded() {
        if (askedNotificationPermissionThisSession) {
            return;
        }
        if (NotificationPermissionHelper.requestIfNeeded(this, notificationPermissionLauncher)) {
            askedNotificationPermissionThisSession = true;
        }
    }

    private static class GroceryAdapter extends ListAdapter<GroceryGroupingHelper.Row, GroceryAdapter.ViewHolder> {

        interface OnGroceryItemClickListener {
            void onItemCheckChanged(GroceryItemEntity item, boolean isChecked);
            void onItemDeleted(GroceryItemEntity item);
        }

        private static final DiffUtil.ItemCallback<GroceryGroupingHelper.Row> DIFF_CALLBACK =
                new DiffUtil.ItemCallback<GroceryGroupingHelper.Row>() {
                    @Override
                    public boolean areItemsTheSame(@NonNull GroceryGroupingHelper.Row oldItem,
                                                    @NonNull GroceryGroupingHelper.Row newItem) {
                        return oldItem.item.getId() == newItem.item.getId();
                    }

                    @Override
                    public boolean areContentsTheSame(@NonNull GroceryGroupingHelper.Row oldItem,
                                                    @NonNull GroceryGroupingHelper.Row newItem) {
                        return Objects.equals(oldItem.heading, newItem.heading)
                                && GroceryGroupingHelper.sameItemContents(oldItem.item, newItem.item);
                    }
                };

        private final OnGroceryItemClickListener listener;

        GroceryAdapter(OnGroceryItemClickListener listener) {
            super(DIFF_CALLBACK);
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_grocery, parent, false);
            return new ViewHolder(view);
        }

        private static int categoryLabel(String category) {
            switch (category) {
                case "Produce": return R.string.grocery_category_produce;
                case "Dairy": return R.string.grocery_category_dairy;
                case "Spices": return R.string.grocery_category_spices;
                case "Grains & Pulses": return R.string.grocery_category_grains;
                default: return R.string.grocery_category_general;
            }
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            GroceryGroupingHelper.Row row = getItem(position);
            GroceryItemEntity item = row.item;
            holder.heading.setVisibility(row.heading == null ? View.GONE : View.VISIBLE);
            if (row.heading != null) {
                Context context = holder.itemView.getContext();
                String label = context.getString(categoryLabel(row.heading));
                holder.heading.setText(item.isPurchased()
                        ? context.getString(R.string.grocery_category_purchased, label) : label);
            }

            holder.tvGroceryName.setText(item.getName());
            if (item.getSource() != null && !item.getSource().isEmpty()) {
                holder.tvGrocerySource.setText(
                        holder.itemView.getContext().getString(R.string.label_source_prefix, item.getSource()));
                holder.tvGrocerySource.setVisibility(View.VISIBLE);
            } else {
                holder.tvGrocerySource.setVisibility(View.GONE);
            }

            android.content.Context ctx = holder.itemView.getContext();
            String source = item.getSource() != null && !item.getSource().isEmpty()
                    ? ctx.getString(R.string.label_source_prefix, item.getSource())
                    : "";
            holder.cbItem.setContentDescription(source.isEmpty()
                    ? item.getName()
                    : ctx.getString(R.string.desc_grocery_item_with_source, item.getName(), source));
            AccessibilityUtils.setStateDescription(holder.cbItem, ctx.getString(
                    item.isPurchased() ? R.string.a11y_purchased : R.string.a11y_not_purchased));
            holder.btnDeleteGrocery.setContentDescription(
                    ctx.getString(R.string.desc_delete_grocery_item, item.getName()));

            holder.cbItem.setOnCheckedChangeListener(null);
            holder.cbItem.setChecked(item.isPurchased());

            applyStrikeThrough(holder.tvGroceryName, item.isPurchased());
            holder.itemView.setAlpha(item.isPurchased() ? 0.6f : 1.0f);

            holder.cbItem.setOnCheckedChangeListener((buttonView, isChecked) -> {
                // Keep the submitted row unchanged until Room emits the updated list.
                AccessibilityUtils.setStateDescription(holder.cbItem, ctx.getString(
                        isChecked ? R.string.a11y_purchased : R.string.a11y_not_purchased));
                applyStrikeThrough(holder.tvGroceryName, isChecked);
                holder.itemView.setAlpha(isChecked ? 0.6f : 1.0f);
                if (listener != null) {
                    listener.onItemCheckChanged(item, isChecked);
                }
            });

            holder.btnDeleteGrocery.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onItemDeleted(item);
                }
            });
        }

        private void applyStrikeThrough(TextView textView, boolean strike) {
            if (strike) {
                textView.setPaintFlags(textView.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            } else {
                textView.setPaintFlags(textView.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
            }
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            CheckBox cbItem;
            TextView heading;
            TextView tvGroceryName;
            TextView tvGrocerySource;
            ImageButton btnDeleteGrocery;

            ViewHolder(View itemView) {
                super(itemView);
                heading = itemView.findViewById(R.id.tvGroceryHeading);
                AccessibilityUtils.setHeading(heading);
                cbItem = itemView.findViewById(R.id.cbGroceryItem);
                tvGroceryName = itemView.findViewById(R.id.tvGroceryName);
                tvGrocerySource = itemView.findViewById(R.id.tvGrocerySource);
                btnDeleteGrocery = itemView.findViewById(R.id.btnDeleteGrocery);
            }
        }
    }
}
