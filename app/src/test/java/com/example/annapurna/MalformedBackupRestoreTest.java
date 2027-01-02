// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.Application;
import android.net.Uri;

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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Issue #539: a damaged backup, or a file from another app, must fail
 * safely. {@code BackupHelper.importFullBackup} signals failure with an
 * empty bundle; Settings then shows the import-failed dialog and never
 * starts database writes, so existing data stays untouched. These tests
 * cover the empty / truncated / wrong-format / missing-field shapes not
 * already covered by {@link CorruptedBackupRestoreTest}.
 */
@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, sdk = 35)
public class MalformedBackupRestoreTest {
    private static final String RECIPE = "{\"name\":\"Poha\",\"chef\":\"Mom\"}";
    private static final String VALID = "{\"recipes\":[" + RECIPE + "]}";

    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private BackupHelper.BackupBundle restore(byte[] bytes) throws Exception {
        File file = temp.newFile();
        Files.write(file.toPath(), bytes);
        return BackupHelper.importFullBackup(RuntimeEnvironment.getApplication(), Uri.fromFile(file));
    }

    private BackupHelper.BackupBundle restore(String text) throws Exception {
        return restore(text.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] archive(String entryName, String content) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("recipe_photos/test.jpg"));
            zip.write(new byte[]{1, 2, 3});
            zip.closeEntry();
            if (entryName != null) {
                zip.putNextEntry(new ZipEntry(entryName));
                zip.write(content.getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    @Test
    public void emptyAndWhitespaceOnlyFilesAreRejected() throws Exception {
        assertTrue(restore(new byte[0]).isEmpty());
        assertTrue(restore("").isEmpty());
        assertTrue(restore("   \n\t  ").isEmpty());
        // A ZIP whose backup.json is empty is not a backup either.
        assertTrue(restore(archive("backup.json", "")).isEmpty());
        assertTrue(restore(archive("backup.json", "  \n ")).isEmpty());
    }

    @Test
    public void wrongFormatAndOtherAppFilesAreRejected() throws Exception {
        for (String text : new String[]{
                "This is not a backup at all.",
                "<?xml version=\"1.0\"?><backup><recipe name=\"Poha\"/></backup>",
                // JSON, but from another app: no recipes array.
                "{\"app\":\"other-app\",\"data\":[{\"title\":\"Poha\"}]}",
                "{\"version\":3}",
                "{}",
                "[]",
                // Valid JSON scalars are not backups.
                "42",
                "\"recipes\"",
                "null",
                "true",
        }) {
            assertTrue(text, restore(text).isEmpty());
        }
        // Random binary garbage (not a ZIP, not UTF-8 JSON).
        assertTrue(restore(new byte[]{0x00, 0x01, (byte) 0xFF, (byte) 0xFE, 0x10, 0x7F}).isEmpty());
    }

    @Test
    public void wrongFieldTypesAreRejected() throws Exception {
        for (String json : new String[]{
                "{\"recipes\":\"Poha\"}",
                "{\"recipes\":{}}",
                "{\"recipes\":42}",
                "{\"recipes\":null}",
                "{\"recipes\":[\"Poha\"]}",
                "{\"recipes\":[42]}",
                "{\"recipes\":[null]}",
                "{\"recipes\":[{\"name\":42,\"chef\":\"Mom\"}]}",
                "{\"recipes\":[{\"name\":\"Poha\",\"chef\":true}]}",
                "{\"recipes\":[" + RECIPE + "],\"mealPlans\":\"Mon\"}",
                "{\"recipes\":[" + RECIPE + "],\"pantryItems\":[42]}",
        }) {
            assertTrue(json, restore(json).isEmpty());
        }
    }

    @Test
    public void truncatedBackupsAreRejected() throws Exception {
        // Cut the valid document at several points: mid-key, mid-string,
        // mid-array and just before the closing braces.
        for (int cut : new int[]{1, 5, 12, 20, VALID.length() - 2, VALID.length() - 1}) {
            assertTrue("cut=" + cut, restore(VALID.substring(0, cut)).isEmpty());
        }
        // Same inside a ZIP archive.
        assertTrue(restore(archive("backup.json", VALID.substring(0, 20))).isEmpty());
        // ZIP with no backup.json at all (e.g. a photo archive).
        assertTrue(restore(archive(null, null)).isEmpty());
        assertTrue(restore(archive("data.json", VALID)).isEmpty());
    }

    @Test
    public void missingRequiredFieldsAreRejected() throws Exception {
        for (String json : new String[]{
                // Blank / whitespace-only required recipe fields.
                "{\"recipes\":[{\"name\":\"  \",\"chef\":\"Mom\"}]}",
                "{\"recipes\":[{\"name\":\"Poha\",\"chef\":\"\"}]}",
                "{\"recipes\":[{}]}",
                // Sections present but the required recipes array missing.
                "{\"mealPlans\":[{\"dayOfWeek\":\"Mon\",\"mealType\":\"Lunch\","
                        + "\"weekStartDate\":\"2026-12-28\",\"recipeName\":\"Poha\"}]}",
                "{\"groceryItems\":[{\"name\":\"Rice\"}]}",
        }) {
            assertTrue(json, restore(json).isEmpty());
        }
    }

    @Test
    public void failedRestoreLeavesExistingMediaUnchanged() throws Exception {
        File photos = temp.newFolder("photos");
        File cache = temp.newFolder("cache");
        File existing = new File(photos, "existing.jpg");
        byte[] original = {7, 8, 9};
        Files.write(existing.toPath(), original);
        // Wrong-format, empty and truncated manifests must roll back the
        // photo extracted from the same archive and keep existing media.
        for (String json : new String[]{
                "{\"app\":\"other-app\"}", "", VALID.substring(0, 20)}) {
            BackupHelper.BackupBundle bundle = BackupHelper.importZip(
                    new ByteArrayInputStream(archive("backup.json", json)), cache, photos, null);
            assertTrue(bundle.isEmpty());
            assertArrayEquals(new String[]{"existing.jpg"}, photos.list());
            assertArrayEquals(original, Files.readAllBytes(existing.toPath()));
            assertArrayEquals(new String[0], cache.list());
        }
    }

    @Test
    public void validBackupStillRestores() throws Exception {
        BackupHelper.BackupBundle plain = restore(VALID);
        assertEquals(1, plain.recipes.size());
        assertEquals("Poha", plain.recipes.get(0).getName());
        assertEquals("Mom", plain.recipes.get(0).getChef());

        BackupHelper.BackupBundle zipped = restore(archive("backup.json", VALID));
        assertEquals(1, zipped.recipes.size());
        assertEquals("Poha", zipped.recipes.get(0).getName());
    }
}
