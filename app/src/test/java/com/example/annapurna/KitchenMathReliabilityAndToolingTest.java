// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class KitchenMathReliabilityAndToolingTest {

    @Test
    public void kitchenMathAndGuidesCalculatesHydrationAirFryerWhistlesBrewsAndCharts() {
        KitchenMathAndGuidesUtil.DoughHydrationResult dough =
                KitchenMathAndGuidesUtil.calculateDoughHydration(500, 325, 10, 100);
        assertEquals(68.18, dough.hydrationPercent, 0.2);
        assertTrue(dough.summaryText().contains("Hydration:"));

        KitchenMathAndGuidesUtil.OvenAirFryerResult af =
                KitchenMathAndGuidesUtil.convertOvenToAirFryer(200, 20);
        assertEquals(185, af.tempC);
        assertEquals(16, af.minutes);

        KitchenMathAndGuidesUtil.OvenAirFryerResult oven =
                KitchenMathAndGuidesUtil.convertAirFryerToOven(185, 16);
        assertEquals(200, oven.tempC);
        assertEquals(20, oven.minutes);

        assertTrue(KitchenMathAndGuidesUtil.adaptWhistlesToElectricAndPot(3).contains("11 mins"));
        assertEquals(180, KitchenMathAndGuidesUtil.calculateChaiRatio(2).milkMl);
        assertEquals(220, KitchenMathAndGuidesUtil.calculateFilterCoffeeRatio(2).milkMl);
        assertFalse(KitchenMathAndGuidesUtil.EGG_TIMING_PRESETS.isEmpty());
        assertEquals(6, KitchenMathAndGuidesUtil.GRAIN_WATER_RATIOS.size());
    }

    @Test
    public void reliabilityAndStorageCoversDraftCapSpaceDryRunAndPaging() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        ReliabilityAndStorageUtil.clearDraft(context);
        assertNull(ReliabilityAndStorageUtil.loadDraft(context));

        ReliabilityAndStorageUtil.saveDraft(context,
                new ReliabilityAndStorageUtil.RecipeDraft("Poha", "Home", "rice", "cook", "tip"));
        ReliabilityAndStorageUtil.RecipeDraft loaded = ReliabilityAndStorageUtil.loadDraft(context);
        assertNotNull(loaded);
        assertEquals("Poha", loaded.title);
        ReliabilityAndStorageUtil.clearDraft(context);
        assertNull(ReliabilityAndStorageUtil.loadDraft(context));

        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 20_000; i++) huge.append('a');
        assertEquals(ReliabilityAndStorageUtil.MAX_INCOMING_SHARE_CHARS,
                ReliabilityAndStorageUtil.sanitizeIncomingShareText(huge.toString()).length());

        org.robolectric.shadows.ShadowStatFs.registerStats(
                context.getCacheDir(), 1024, 512, 512);
        assertTrue(ReliabilityAndStorageUtil.hasEnoughFreeSpace(context.getCacheDir(), 1024L));
        assertTrue(ReliabilityAndStorageUtil.computeStorageBreakdown(context)
                .summaryText(context).contains("Total:"));

        File goodZip = new File(context.getCacheDir(), "dry_run_ok.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(goodZip))) {
            zos.putNextEntry(new ZipEntry("backup.json"));
            zos.write("{\"recipes\":[]}".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        assertTrue(ReliabilityAndStorageUtil.validateBackupZipDryRun(goodZip).valid);
        assertTrue(goodZip.delete());

        File badZip = new File(context.getCacheDir(), "dry_run_bad.zip");
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(badZip))) {
            zos.putNextEntry(new ZipEntry("../evil.json"));
            zos.write("{}".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        assertFalse(ReliabilityAndStorageUtil.validateBackupZipDryRun(badZip).valid);
        assertTrue(badZip.delete());

        assertEquals(20, ReliabilityAndStorageUtil.adjacentRecipeId(Arrays.asList(10, 20, 30), 10, 1));
        assertEquals(-1, ReliabilityAndStorageUtil.adjacentRecipeId(Arrays.asList(10, 20, 30), 10, -1));
    }

    @Test
    public void seasonalGreetingsFiveSpiceThemesAndTalkBackDescriptionsExist() {
        assertEquals(R.string.greeting_season_makarsankranti,
                GreetingUtils.getSeasonalGreetingSubtitleRes(1, 14));
        assertEquals(R.string.greeting_season_holi,
                GreetingUtils.getSeasonalGreetingSubtitleRes(3, 10));
        assertEquals(R.string.greeting_season_monsoon,
                GreetingUtils.getSeasonalGreetingSubtitleRes(7, 1));
        assertEquals(R.string.greeting_season_onam,
                GreetingUtils.getSeasonalGreetingSubtitleRes(9, 5));
        assertEquals(R.string.greeting_season_diwali,
                GreetingUtils.getSeasonalGreetingSubtitleRes(11, 1));

        int[] themeStyles = {
                R.style.Theme_Annapurna_Kesar,
                R.style.Theme_Annapurna_Tulsi,
                R.style.Theme_Annapurna_Mitti,
                R.style.Theme_Annapurna_Masala,
                R.style.Theme_Annapurna_Haldi
        };
        assertEquals(5, themeStyles.length);
        for (int style : themeStyles) {
            assertTrue(style != 0);
        }

        Context context = RuntimeEnvironment.getApplication();
        assertFalse(context.getString(R.string.desc_share).isEmpty());
        assertFalse(context.getString(R.string.kitchen_tools_opt_math_guides).isEmpty());
        assertFalse(context.getString(R.string.settings_storage_breakdown_title).isEmpty());
    }
}
