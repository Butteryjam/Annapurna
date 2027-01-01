package com.example.annapurna;

import android.content.Context;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import androidx.appcompat.widget.AppCompatImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** A transactional editor for reordering the newline-delimited recipe rows. */
final class RecipeLineReorderDialog {
    private RecipeLineReorderDialog() {} static class DragHandleView extends AppCompatImageView { DragHandleView(Context context) { super(context); } @Override public boolean performClick() { return super.performClick(); } }

    static void show(Context context, String title, String text, Consumer<String> onDone) {
        List<String> lines = RecipeLineOrder.parse(text);

        RecyclerView list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setNestedScrollingEnabled(true);
        LineAdapter adapter = new LineAdapter(context, lines);
        list.setAdapter(adapter);

        ItemTouchHelper touchHelper =
                new ItemTouchHelper(
                        new ItemTouchHelper.Callback() {
                            @Override
                            public int getMovementFlags(
                                    RecyclerView recyclerView,
                                    RecyclerView.ViewHolder viewHolder) {
                                return makeMovementFlags(
                                        ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
                            }

                            @Override
                            public boolean onMove(
                                    RecyclerView recyclerView,
                                    RecyclerView.ViewHolder source,
                                    RecyclerView.ViewHolder target) {
                                adapter.move(
                                        source.getBindingAdapterPosition(),
                                        target.getBindingAdapterPosition());
                                return true;
                            }

                            @Override
                            public void onSwiped(
                                    RecyclerView.ViewHolder viewHolder, int direction) {}

                            @Override
                            public boolean isLongPressDragEnabled() {
                                return false;
                            }

                            @Override
                            public boolean isItemViewSwipeEnabled() {
                                return false;
                            }
                        });
        touchHelper.attachToRecyclerView(list);
        adapter.setDragStarter(holder -> touchHelper.startDrag(holder));

        int maxHeight =
                (int) (context.getResources().getDisplayMetrics().heightPixels * 0.55f);
        list.setLayoutParams(
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight));

        MaterialAlertDialogBuilder builder =
                new MaterialAlertDialogBuilder(context)
                        .setTitle(title)
                        .setView(list)
                        .setNegativeButton(R.string.action_cancel, null)
                        .setPositiveButton(
                                R.string.action_done,
                                (dialog, which) -> onDone.accept(adapter.joinedText()));
        builder.show();
    }

    private interface DragStarter {
        void start(RecyclerView.ViewHolder holder);
    }

    private static final class LineHolder extends RecyclerView.ViewHolder {
        final DragHandleView handle;
        final TextView text;
        final MaterialButton up;
        final MaterialButton down;

        LineHolder(
                View itemView,
                DragHandleView handle,
                TextView text,
                MaterialButton up,
                MaterialButton down) {
            super(itemView);
            this.handle = handle;
            this.text = text;
            this.up = up;
            this.down = down;
        }
    }

    private static final class LineAdapter extends RecyclerView.Adapter<LineHolder> {
        private final Context context;
        private final List<String> lines;
        private DragStarter dragStarter;

        LineAdapter(Context context, List<String> lines) {
            this.context = context;
            this.lines = new ArrayList<>(lines);
        }

        void setDragStarter(DragStarter starter) {
            dragStarter = starter;
        }

        @Override
        public LineHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setOrientation(LinearLayout.HORIZONTAL);
            int pad = (int) (12 * context.getResources().getDisplayMetrics().density);
            row.setPadding(pad, pad / 2, pad, pad / 2);

            DragHandleView handle = new DragHandleView(context) {
                @Override public boolean performClick() { return super.performClick(); }
            };
            handle.setImageResource(R.drawable.ic_drag_handle);
            handle.setPadding(pad, pad, pad, pad);
            handle.setContentDescription(
                    context.getString(R.string.recipe_reorder_drag_handle));
            row.addView(handle, new LinearLayout.LayoutParams(pad * 4, pad * 4));

            TextView text = new TextView(context);
            text.setTextSize(15);
            text.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(
                    text,
                    new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            MaterialButton up = iconButton(R.drawable.ic_arrow_upward);
            up.setContentDescription(context.getString(R.string.recipe_reorder_move_up));
            row.addView(up, new LinearLayout.LayoutParams(pad * 4, pad * 4));
            MaterialButton down = iconButton(R.drawable.ic_arrow_downward);
            down.setContentDescription(
                    context.getString(R.string.recipe_reorder_move_down));
            row.addView(down, new LinearLayout.LayoutParams(pad * 4, pad * 4));
            return new LineHolder(row, handle, text, up, down);
        }

        private MaterialButton iconButton(int iconRes) {
            MaterialButton button = new MaterialButton(context);
            button.setIconResource(iconRes);
            button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_TOP);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setInsetTop(0);
            button.setInsetBottom(0);
            button.setPadding(0, 0, 0, 0);
            return button;
        }

        @Override
        public void onBindViewHolder(LineHolder holder, int position) {
            holder.text.setText(lines.get(position));
            holder.text.setContentDescription(
                    context.getString(
                            R.string.recipe_reorder_row, position + 1, lines.get(position)));
            holder.up.setEnabled(position > 0);
            holder.down.setEnabled(position < lines.size() - 1);
            holder.up.setOnClickListener(
                    v ->
                            move(
                                    holder.getBindingAdapterPosition(),
                                    holder.getBindingAdapterPosition() - 1));
            holder.down.setOnClickListener(
                    v ->
                            move(
                                    holder.getBindingAdapterPosition(),
                                    holder.getBindingAdapterPosition() + 1));
            holder.handle.setOnTouchListener(
                    (v, event) -> {
                        if (event.getActionMasked() == MotionEvent.ACTION_UP) { v.performClick(); }
                        if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                                && dragStarter != null) dragStarter.start(holder);
                        return true;
                    });
        }

        @Override
        public int getItemCount() {
            return lines.size();
        }

        void move(int from, int to) {
            if (!RecipeLineOrder.move(lines, from, to)) return;
            notifyItemMoved(from, to);
            notifyItemRangeChanged(Math.min(from, to), Math.abs(to - from) + 1);
        }

        String joinedText() {
            return RecipeLineOrder.serialize(lines);
        }
    }
}
