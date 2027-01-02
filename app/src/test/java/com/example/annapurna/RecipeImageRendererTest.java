// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.view.ContextThemeWrapper;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(RobolectricTestRunner.class)
@Config(application = AnnapurnaApp.class, sdk = 35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RecipeImageRendererTest {

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private AnnapurnaApp app;
    private AppDatabase db;

    @Before
    public void setUp() {
        app = (AnnapurnaApp) RuntimeEnvironment.getApplication();
        db = AppDatabase.getInstance(app);
    }

    @After
    public void cleanUp() throws Exception {
        app.getDiskIOExecutor().submit(db::clearAllTables).get(5, TimeUnit.SECONDS);
    }

    private Context context(boolean night, float fontScale) {
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.setLocale(Locale.ENGLISH);
        config.fontScale = fontScale;
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (night ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return new ContextThemeWrapper(
                app.createConfigurationContext(config), R.style.Theme_Annapurna_Kesar);
    }

    private static RecipeEntity dal() {
        RecipeEntity recipe = new RecipeEntity("Dal", "Dadi", "Dinner", "");
        recipe.setServings(2);
        recipe.setPrepTimeMinutes(10);
        recipe.setCookTimeMinutes(25);
        recipe.setIngredients("2 cups dal\nFor the tadka:\n1 tsp cumin");
        recipe.setInstructions("1. Boil the **dal**.\n- Keep it warm\nServe hot.");
        return recipe;
    }

    private static RecipeEntity longRecipe() {
        RecipeEntity recipe = dal();
        StringBuilder ingredients = new StringBuilder();
        StringBuilder steps = new StringBuilder();
        for (int i = 1; i <= 40; i++) {
            ingredients.append("2 cups ingredient number ").append(i).append('\n');
            steps.append(i).append(". Stir slowly on a low flame until the oil separates, then add ")
                    .append("the next part and cover the pan so that nothing sticks or burns.\n");
        }
        recipe.setIngredients(ingredients.toString());
        recipe.setInstructions(steps.toString());
        return recipe;
    }

    private List<String> text(RecipeEntity recipe, int servings) {
        List<String> text = new ArrayList<>();
        for (RecipeImageRenderer.Paragraph paragraph : RecipeImageRenderer.paragraphsFor(
                context(false, 1f), recipe, servings, false)) {
            text.add(paragraph.marker != null
                    ? paragraph.marker + " " + paragraph.text : paragraph.text.toString());
        }
        return text;
    }

    private List<File> write(Context context, RecipeEntity recipe) throws IOException {
        return new RecipeImageRenderer(context, recipe, recipe.getServings(), false)
                .writePages(new File(temp.getRoot(), "recipe_images"));
    }

    private static Bitmap read(File file) {
        Bitmap bitmap = BitmapFactory.decodeFile(file.getPath());
        assertNotNull(file + " is a picture", bitmap);
        return bitmap;
    }

    @Test
    public void textFollowsTheScreenAndTheChosenServings() {
        assertEquals(Arrays.asList(
                "Dal",
                "Chef: Dadi",
                "Prep: 10m" + RecipeDetailHelper.META_SEPARATOR + "Cook: 25m"
                        + RecipeDetailHelper.META_SEPARATOR + "4 Servings",
                "Ingredients",
                "\u2022 4 cups dal",
                "For the tadka",
                "\u2022 2 tsp cumin",
                "Cooking instructions",
                "1. Boil the dal.",
                "\u2022 Keep it warm",
                "Serve hot."), text(dal(), 4));
    }

    @Test
    public void missingDetailsLeaveNoEmptyLabels() {
        RecipeEntity recipe = new RecipeEntity("Dal", " ", "", "");
        recipe.setServings(1);
        recipe.setPrepTimeMinutes(0);
        recipe.setCookTimeMinutes(0);
        recipe.setIngredients(null);
        recipe.setInstructions(" \n ");
        assertEquals(Arrays.asList("Dal", "1 Serving"), text(recipe, 1));
    }

    @Test
    public void privateNotesAndLinksAreNotInThePicture() {
        RecipeEntity recipe = dal();
        recipe.setSecretTip("secret tip");
        recipe.setCookingNotes("private note");
        recipe.setVideoPath("https://example.com/video");
        assertEquals(text(dal(), 2), text(recipe, 2));
    }

    @Test
    public void shortRecipeIsOnePicture() throws Exception {
        List<File> files = write(context(false, 1f), dal());
        assertEquals(1, files.size());
        Bitmap page = read(files.get(0));
        assertEquals(RecipeImageRenderer.PAGE_WIDTH, page.getWidth());
        assertTrue(page.getHeight() < RecipeImageRenderer.MAX_PAGE_HEIGHT);
    }

    @Test
    public void longRecipeIsSeveralPicturesAndNoneIsTooTall() throws Exception {
        List<File> files = write(context(false, 1f), longRecipe());
        assertTrue("pages: " + files.size(), files.size() > 2);
        for (File file : files) {
            Bitmap page = read(file);
            assertEquals(RecipeImageRenderer.PAGE_WIDTH, page.getWidth());
            assertTrue(page.getHeight() <= RecipeImageRenderer.MAX_PAGE_HEIGHT);
        }
    }

    @Test
    public void wordWiderThanThePictureWrapsInsideTheMargin() throws Exception {
        RecipeEntity recipe = dal();
        String longWord = String.join("", Collections.nCopies(40, "Wwwwww"));
        recipe.setName(longWord);
        recipe.setIngredients(longWord);
        recipe.setInstructions(longWord);
        int header = app.getColor(R.color.kesar_container);
        int background = app.getColor(R.color.kesar_bg_light);
        for (File file : write(context(false, 1f), recipe)) {
            Bitmap page = read(file);
            // Text, or even a part of one letter, would add a third color to the margin.
            for (int x = page.getWidth() - RecipeImageRenderer.MARGIN + 2; x < page.getWidth(); x++) {
                for (int y = 0; y < page.getHeight(); y++) {
                    int color = page.getPixel(x, y);
                    if (color != header && color != background) fail("Text at " + x + "," + y);
                }
            }
        }
    }

    @Test
    public void phoneFontSizeDoesNotChangeThePicture() throws Exception {
        Bitmap normal = read(write(context(false, 1f), dal()).get(0));
        Bitmap large = read(write(context(false, 2f), dal()).get(0));
        assertTrue(normal.sameAs(large));
    }

    @Test
    public void pictureUsesTheLightOrDarkTheme() throws Exception {
        Bitmap light = read(write(context(false, 1f), dal()).get(0));
        Bitmap dark = read(write(context(true, 1f), dal()).get(0));
        int x = 4;
        assertEquals(context(false, 1f).getColor(R.color.kesar_bg_light),
                light.getPixel(x, light.getHeight() - 1));
        assertEquals(context(true, 1f).getColor(R.color.kesar_bg_dark),
                dark.getPixel(x, dark.getHeight() - 1));
        assertNotEquals(light.getPixel(x, 0), dark.getPixel(x, 0));
    }

    @Test
    public void newShareRemovesOldPicturesButKeepsTheZip() throws Exception {
        File zip = temp.newFile("Dal.zip");
        List<File> old = write(context(false, 1f), longRecipe());
        List<File> now = write(context(false, 1f), dal());
        for (File file : old) assertFalse(file + " was removed", file.exists());
        assertTrue(now.get(0).exists());
        assertTrue(zip.exists());
    }

    @Test
    public void folderThatCannotBeCreatedIsAnError() throws Exception {
        File notAFolder = temp.newFile("recipe_images");
        try {
            new RecipeImageRenderer(context(false, 1f), dal(), 2, false).writePages(
                    new File(notAFolder, "inside"));
            fail("Expected an IOException");
        } catch (IOException expected) {
            assertTrue("the file is untouched", notAFolder.isFile());
        }
    }

    @Test
    public void shareMenuSendsOnePictureForAShortRecipe() throws Exception {
        Intent send = shareAsImage(dal());
        assertEquals(Intent.ACTION_SEND, send.getAction());
        Uri picture = send.getParcelableExtra(Intent.EXTRA_STREAM);
        assertNotNull(picture);
        assertReadable(send, Collections.singletonList(picture));
    }

    @Test
    public void shareMenuSendsEveryPictureOfALongRecipe() throws Exception {
        Intent send = shareAsImage(longRecipe());
        assertEquals(Intent.ACTION_SEND_MULTIPLE, send.getAction());
        List<Uri> pictures = send.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
        assertNotNull(pictures);
        assertTrue("pictures: " + pictures.size(), pictures.size() > 2);
        assertReadable(send, pictures);
    }

    /** The receiving app may only open a picture that is in the clip data of the intent. */
    private void assertReadable(Intent send, List<Uri> pictures) throws IOException {
        assertEquals("image/png", send.getType());
        assertNotEquals(0, send.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);
        assertNotNull(send.getClipData());
        assertEquals(pictures.size(), send.getClipData().getItemCount());
        for (int i = 0; i < pictures.size(); i++) {
            assertEquals(pictures.get(i), send.getClipData().getItemAt(i).getUri());
            assertEquals(app.getPackageName() + ".fileprovider", pictures.get(i).getAuthority());
            app.getContentResolver().openInputStream(pictures.get(i)).close();
        }
    }

    /** Opens the recipe, taps Share, picks "Share as Image" and returns the intent that is sent. */
    private Intent shareAsImage(RecipeEntity recipe) throws Exception {
        // FileProvider remembers the cache folder of the previous test until it is created again.
        app.getContentResolver()
                .acquireContentProviderClient(app.getPackageName() + ".fileprovider").close();
        int id = app.getDiskIOExecutor().submit(() -> {
            db.clearAllTables();
            return (int) db.recipeDao().insertRecipe(recipe);
        }).get(5, TimeUnit.SECONDS);
        try (ActivityController<RecipeDetailActivity> controller = Robolectric.buildActivity(
                RecipeDetailActivity.class, new Intent(app, RecipeDetailActivity.class)
                        .putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, id))) {
            RecipeDetailActivity activity = controller.setup().get();
            TextView title = activity.findViewById(R.id.txtDetailTitle);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (!"Dal".contentEquals(title.getText())) {
                waitALittle(deadline, "The recipe did not load");
            }
            while (Shadows.shadowOf(app).getNextStartedActivity() != null) {
                // Forget anything that was opened before the share.
            }
            activity.findViewById(R.id.btnDetailShare).performClick();
            ListView options = ((AlertDialog) ShadowAlertDialog.getLatestDialog()).getListView();
            int position = -1;
            for (int i = 0; i < options.getCount(); i++) {
                if (activity.getString(R.string.option_share_image)
                        .equals(options.getAdapter().getItem(i).toString())) position = i;
            }
            options.performItemClick(null, position, position);

            Intent chooser;
            while ((chooser = Shadows.shadowOf(app).getNextStartedActivity()) == null) {
                waitALittle(deadline, "Nothing was shared");
            }
            assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
            Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
            assertNotNull(send);
            return send;
        }
    }

    private static void waitALittle(long deadline, String message) throws InterruptedException {
        if (System.nanoTime() > deadline) fail(message);
        ShadowLooper.idleMainLooper();
        Thread.sleep(20);
    }
}
