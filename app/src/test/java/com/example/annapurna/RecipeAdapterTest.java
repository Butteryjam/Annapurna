// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class RecipeAdapterTest {

    private Context themedContext;

    @Before
    public void setUp() {
        themedContext = new ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_Annapurna);
    }

    @Test
    public void diffCallback_detectsVideoSourceChangeWithSamePath() {
        String path = "https://youtu.be/abc123";
        RecipeEntity original = new RecipeEntity("Chai", "Mom", "Beverages", path);
        RecipeEntity updated = new RecipeEntity("Chai", "Mom", "Beverages", path);
        original.setId(42);
        updated.setId(42);
        assertTrue(RecipeAdapter.DIFF_CALLBACK.areContentsTheSame(original, updated));

        updated.setVideoSource(LinkParserUtil.SOURCE_YOUTUBE);

        assertTrue(RecipeAdapter.DIFF_CALLBACK.areItemsTheSame(original, updated));
        assertFalse(RecipeAdapter.DIFF_CALLBACK.areContentsTheSame(original, updated));
    }

    @Test
    public void diffCallback_distinguishesIdenticalCopiesFromDifferentIds() {
        RecipeEntity original = chaiWithId();
        RecipeEntity copy = chaiWithId();

        assertTrue(RecipeAdapter.DIFF_CALLBACK.areItemsTheSame(original, copy));
        assertTrue(RecipeAdapter.DIFF_CALLBACK.areContentsTheSame(original, copy));

        copy.setId(43);

        assertFalse(RecipeAdapter.DIFF_CALLBACK.areItemsTheSame(original, copy));
    }

    @Test
    public void diffCallback_detectsIndividualFieldChangesForSameId() {
        assertContentChange("name", recipe -> recipe.setName("Masala Chai"));
        assertContentChange("chef", recipe -> recipe.setChef("Dad"));
        assertContentChange("category", recipe -> recipe.setCategory("Breakfast"));
        assertContentChange("favorite", recipe -> recipe.setFavorite(true));
        assertContentChange("video path", recipe -> recipe.setVideoPath("content://test/chai.mp4"));
        assertContentChange("thumbnail", recipe -> recipe.setThumbnailUrl("https://example.com/chai.jpg"));
        assertContentChange("prep time", recipe -> recipe.setPrepTimeMinutes(5));
        assertContentChange("cook time", recipe -> recipe.setCookTimeMinutes(10));
        assertContentChange("difficulty", recipe -> recipe.setDifficulty("Easy"));
        assertContentChange("servings", recipe -> recipe.setServings(recipe.getServings() + 1));
        assertContentChange("ingredients", recipe -> recipe.setIngredients("Tea leaves"));
        assertContentChange("instructions", recipe -> recipe.setInstructions("Steep the tea"));
    }

    @Test
    public void localizeCategory_handlesLegacyAndCustomNames() {
        assertEquals(themedContext.getString(R.string.cat_sweets),
                RecipeAdapter.localizeCategory(themedContext, "Dessert"));
        assertEquals(themedContext.getString(R.string.cat_beverages),
                RecipeAdapter.localizeCategory(themedContext, "Beverage"));
        assertEquals(themedContext.getString(R.string.cat_general),
                RecipeAdapter.localizeCategory(themedContext, "General"));
        assertEquals("Street Food", RecipeAdapter.localizeCategory(themedContext, "Street Food"));
        assertEquals("", RecipeAdapter.localizeCategory(themedContext, null));
    }

    @Test
    public void localizeDifficulty_handlesKnownAndUnknownValues() {
        assertEquals(themedContext.getString(R.string.diff_easy),
                RecipeAdapter.localizeDifficulty(themedContext, "Easy"));
        assertEquals(themedContext.getString(R.string.diff_medium),
                RecipeAdapter.localizeDifficulty(themedContext, "medium"));
        assertEquals(themedContext.getString(R.string.diff_hard),
                RecipeAdapter.localizeDifficulty(themedContext, "HARD"));
        assertEquals("Expert", RecipeAdapter.localizeDifficulty(themedContext, "Expert"));
        assertEquals("", RecipeAdapter.localizeDifficulty(themedContext, null));
    }

    @Test
    public void bind_separatesCategoryPillAndMetaAndHidesBlankChef() {
        View itemView = LayoutInflater.from(themedContext).inflate(R.layout.item_recipe, null, false);
        RecipeEntity recipe = new RecipeEntity("Kanda Poha", "   ", "Breakfast", "");
        recipe.setPrepTimeMinutes(10);
        recipe.setCookTimeMinutes(10);
        recipe.setDifficulty("Easy");

        new RecipeAdapter.RecipeViewHolder(itemView).bind(recipe, null);

        assertEquals(View.GONE, itemView.findViewById(R.id.txtItemChef).getVisibility());
        assertEquals(View.VISIBLE, itemView.findViewById(R.id.txtItemCategory).getVisibility());
        assertEquals(themedContext.getString(R.string.cat_breakfast),
                ((TextView) itemView.findViewById(R.id.txtItemCategory)).getText().toString());
        assertEquals(View.VISIBLE, itemView.findViewById(R.id.txtItemMeta).getVisibility());
        String meta = ((TextView) itemView.findViewById(R.id.txtItemMeta)).getText().toString();
        assertEquals("20m • " + themedContext.getString(R.string.diff_easy), meta);
        assertEquals(View.GONE, itemView.findViewById(R.id.imgThumbPlayOverlay).getVisibility());
    }

    @Test
    public void bind_showsPlayOverlayAndBadgeForYouTubeUrl() {
        View itemView = LayoutInflater.from(themedContext).inflate(R.layout.item_recipe, null, false);
        RecipeEntity recipe = new RecipeEntity("Chai", "Mom", "Beverages", "https://youtu.be/abc123");

        new RecipeAdapter.RecipeViewHolder(itemView).bind(recipe, null);

        assertEquals(View.VISIBLE, itemView.findViewById(R.id.imgThumbPlayOverlay).getVisibility());
        assertEquals(View.VISIBLE, itemView.findViewById(R.id.imgItemVideoBadge).getVisibility());
    }

    @Test
    public void bind_showsPlayOverlayAndBadgeForInstagramSource() {
        RecipeAdapter.RecipeViewHolder holder = createHolder();
        RecipeEntity recipe = new RecipeEntity("Chai", "", "Beverages", "https://example.com/reel");
        recipe.setVideoSource(LinkParserUtil.SOURCE_INSTAGRAM);

        holder.bind(recipe, null);

        assertEquals(View.VISIBLE, holder.itemView.findViewById(R.id.imgThumbPlayOverlay).getVisibility());
        assertEquals(View.VISIBLE, holder.itemView.findViewById(R.id.imgItemVideoBadge).getVisibility());
    }

    @Test
    public void bind_showsPlayOverlayAndBadgeForLocalVideo() {
        RecipeAdapter.RecipeViewHolder holder = createHolder();
        RecipeEntity recipe = new RecipeEntity("Chai", "", "Beverages", "content://test/chai.mp4");

        holder.bind(recipe, null);

        assertEquals(View.VISIBLE, holder.itemView.findViewById(R.id.imgThumbPlayOverlay).getVisibility());
        assertEquals(View.VISIBLE, holder.itemView.findViewById(R.id.imgItemVideoBadge).getVisibility());
    }

    @Test
    public void bind_showsOnlyBadgeForGenericWebLink() {
        RecipeAdapter.RecipeViewHolder holder = createHolder();
        RecipeEntity recipe = new RecipeEntity("Chai", "", "Beverages", "https://example.com/chai");

        holder.bind(recipe, null);

        assertEquals(View.GONE, holder.itemView.findViewById(R.id.imgThumbPlayOverlay).getVisibility());
        assertEquals(View.VISIBLE, holder.itemView.findViewById(R.id.imgItemVideoBadge).getVisibility());
    }

    @Test
    public void bind_showsAccessibleOverflowButtonForRecipeActions() {
        RecipeAdapter.RecipeViewHolder holder = createHolder();
        RecipeEntity recipe = new RecipeEntity("Chai", "Mom", "Beverages", "");

        holder.bind(recipe, null);

        View moreOptions = holder.itemView.findViewById(R.id.btnItemMoreOptions);
        assertEquals(themedContext.getString(R.string.desc_recipe_options, "Chai"),
                moreOptions.getContentDescription());
        assertTrue(moreOptions.isClickable());
    }

    @Test
    public void bind_replacesOptionalDetailsAndFavoriteStateWhenReusingHolder() {
        RecipeAdapter.RecipeViewHolder holder = createHolder();
        View itemView = holder.itemView;
        TextView chef = itemView.findViewById(R.id.txtItemChef);
        TextView category = itemView.findViewById(R.id.txtItemCategory);
        TextView meta = itemView.findViewById(R.id.txtItemMeta);
        View favorite = itemView.findViewById(R.id.btnItemFavorite);
        RecipeEntity first = new RecipeEntity("Chai", "  Mom  ", "Beverages", "https://youtu.be/abc123");
        first.setFavorite(true);
        first.setCookTimeMinutes(10);
        holder.bind(first, null);

        assertEquals(View.VISIBLE, chef.getVisibility());
        String chefLabel = themedContext.getString(R.string.label_by_chef, "Mom");
        assertEquals(chefLabel, chef.getText().toString());
        assertEquals(View.VISIBLE, category.getVisibility());
        assertEquals(View.VISIBLE, meta.getVisibility());
        assertEquals("10m", meta.getText().toString());
        assertEquals(themedContext.getString(R.string.desc_remove_from_favorites, "Chai"),
                favorite.getContentDescription());
        assertEquals(themedContext.getString(R.string.a11y_favorite),
                ViewCompat.getStateDescription(favorite));

        RecipeEntity second = new RecipeEntity("Poha", null, null, "   ");
        AtomicReference<RecipeEntity> toggledRecipe = new AtomicReference<>();
        holder.bind(second, new RecipeAdapter.OnRecipeClickListener() {
            @Override
            public void onRecipeClick(RecipeEntity recipe) {
                throw new AssertionError("Favorite click opened the recipe");
            }

            @Override
            public void onFavoriteToggle(RecipeEntity recipe) {
                toggledRecipe.set(recipe);
            }
        });

        assertHiddenAndEmpty(chef);
        assertHiddenAndEmpty(category);
        assertHiddenAndEmpty(meta);
        assertEquals(View.GONE, itemView.findViewById(R.id.imgThumbPlayOverlay).getVisibility());
        assertEquals(View.GONE, itemView.findViewById(R.id.imgItemVideoBadge).getVisibility());
        String notFavorite = themedContext.getString(R.string.a11y_not_favorite);
        assertEquals(themedContext.getString(R.string.desc_open_recipe, "Poha", notFavorite),
                itemView.getContentDescription());
        assertEquals(themedContext.getString(R.string.desc_add_to_favorites, "Poha"),
                favorite.getContentDescription());
        assertEquals(notFavorite, ViewCompat.getStateDescription(favorite));
        assertTrue(favorite.performClick());
        assertSame(second, toggledRecipe.get());
    }

    private RecipeAdapter.RecipeViewHolder createHolder() {
        View itemView = LayoutInflater.from(themedContext).inflate(R.layout.item_recipe, null, false);
        return new RecipeAdapter.RecipeViewHolder(itemView);
    }

    private static void assertHiddenAndEmpty(TextView view) {
        assertEquals(View.GONE, view.getVisibility());
        assertEquals("", view.getText().toString());
    }

    private static RecipeEntity chaiWithId() {
        RecipeEntity recipe = new RecipeEntity("Chai", "Mom", "Beverages", "");
        recipe.setId(42);
        return recipe;
    }

    private static void assertContentChange(String field, Consumer<RecipeEntity> change) {
        RecipeEntity original = chaiWithId();
        RecipeEntity updated = chaiWithId();
        change.accept(updated);

        assertTrue(field, RecipeAdapter.DIFF_CALLBACK.areItemsTheSame(original, updated));
        assertFalse(field, RecipeAdapter.DIFF_CALLBACK.areContentsTheSame(original, updated));
    }
}
