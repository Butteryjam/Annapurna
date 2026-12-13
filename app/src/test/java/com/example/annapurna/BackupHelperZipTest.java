// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.content.Context;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class BackupHelperZipTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void isSafeSingleFilename_acceptsNormalNamesAndRejectsTraversal() {
        assertTrue(BackupHelper.isSafeSingleFilename("photo_halwa_123.jpg"));
        assertTrue(BackupHelper.isSafeSingleFilename("restored_dish.png"));

        assertFalse(BackupHelper.isSafeSingleFilename(null));
        assertFalse(BackupHelper.isSafeSingleFilename(""));
        assertFalse(BackupHelper.isSafeSingleFilename("."));
        assertFalse(BackupHelper.isSafeSingleFilename("../secret.jpg"));
        assertFalse(BackupHelper.isSafeSingleFilename("sub/dir/photo.jpg"));
        assertFalse(BackupHelper.isSafeSingleFilename("sub\\photo.jpg"));
    }

    @Test
    public void writeAndReadBackupZip_preservesPhotosAndOptionalVideos() throws Exception {
        File sourcePhotosDir = tempFolder.newFolder("src", MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
        File sourceVideosDir = tempFolder.newFolder("src", MediaStorageCleanupUtil.DIR_RECIPE_VIDEOS);
        File photoFile = new File(sourcePhotosDir, "recipe_photo.jpg");
        File videoFile = new File(sourceVideosDir, "recipe_clip.mp4");
        writeBytes(photoFile, "photo-bytes".getBytes(StandardCharsets.UTF_8));
        writeBytes(videoFile, "video-bytes".getBytes(StandardCharsets.UTF_8));

        RecipeEntity recipe = new RecipeEntity(
                "Masala Chai", "Mom", "Beverages", videoFile.toURI().toString());
        recipe.setVideoSource(LinkParserUtil.SOURCE_LOCAL);
        recipe.setThumbnailUrl(photoFile.toURI().toString());

        BackupHelper.BackupBundle bundle = new BackupHelper.BackupBundle();
        bundle.recipes.add(recipe);

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        assertTrue(BackupHelper.writeBackupZipToStream(baos, bundle, sourcePhotosDir, sourceVideosDir));

        File destPhotosDir = tempFolder.newFolder("dst_photos");
        File destVideosDir = tempFolder.newFolder("dst_videos");
        BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(
                new ByteArrayInputStream(baos.toByteArray()), destPhotosDir, destVideosDir);

        assertEquals(1, restored.recipes.size());
        RecipeEntity restoredRecipe = restored.recipes.get(0);
        assertEquals("Masala Chai", restoredRecipe.getName());
        assertTrue(restoredRecipe.getThumbnailUrl().contains("dst_photos"));
        assertTrue(restoredRecipe.getVideoPath().contains("dst_videos"));
        assertEquals(LinkParserUtil.SOURCE_LOCAL, restoredRecipe.getVideoSource());
    }

    @Test
    public void exportSingleRecipeBundleToCache_writesShareableZipInCache() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        File photosDir = new File(context.getFilesDir(), MediaStorageCleanupUtil.DIR_RECIPE_PHOTOS);
        assertTrue(photosDir.exists() || photosDir.mkdirs());
        File photo = new File(photosDir, "bundle_test.jpg");
        writeBytes(photo, "img-data".getBytes(StandardCharsets.UTF_8));

        RecipeEntity recipe = new RecipeEntity("Besan Ladoo", "Nani", "Sweets", "");
        recipe.setThumbnailUrl(photo.toURI().toString());

        File zipFile = BackupHelper.exportSingleRecipeBundleToCache(context, recipe, false);
        assertNotNull(zipFile);
        assertTrue(zipFile.exists());

        File extractPhotosDir = tempFolder.newFolder("single_photos");
        try (FileInputStream fis = new FileInputStream(zipFile)) {
            BackupHelper.BackupBundle restored = BackupHelper.readBackupZipFromStream(fis, extractPhotosDir, null);
            assertEquals(1, restored.recipes.size());
            assertEquals("Besan Ladoo", restored.recipes.get(0).getName());
            assertTrue(restored.recipes.get(0).getThumbnailUrl().contains("single_photos"));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            photo.delete();
        }
    }

    private static void writeBytes(File file, byte[] bytes) throws Exception {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(bytes);
        }
    }
}
