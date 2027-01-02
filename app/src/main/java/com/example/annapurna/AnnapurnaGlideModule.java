// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.app.ActivityManager;
import android.content.Context;

import androidx.annotation.NonNull;

import com.bumptech.glide.GlideBuilder;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.load.engine.cache.InternalCacheDiskCacheFactory;
import com.bumptech.glide.load.engine.bitmap_recycle.LruBitmapPool;
import com.bumptech.glide.load.engine.cache.LruResourceCache;
import com.bumptech.glide.module.AppGlideModule;

/**
 * Applies {@link RecipeImageCachePolicy} to Glide so recipe thumbnail
 * caches stay bounded on every device instead of using Glide's uncapped
 * defaults. The disk cache stays in internal storage with LRU eviction,
 * so thumbnails viewed once still load offline until they age out.
 */
@GlideModule
public final class AnnapurnaGlideModule extends AppGlideModule {

    /** Assumed memory class when the system service is unavailable. */
    static final int FALLBACK_MEMORY_CLASS_MB = 128;

    @Override
    public void applyOptions(@NonNull Context context, @NonNull GlideBuilder builder) {
        ActivityManager activityManager =
                (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        int memoryClassMb = activityManager != null
                ? activityManager.getMemoryClass()
                : FALLBACK_MEMORY_CLASS_MB;
        boolean lowRamDevice = activityManager != null && activityManager.isLowRamDevice();

        builder.setMemoryCache(new LruResourceCache(
                RecipeImageCachePolicy.memoryCacheBytes(memoryClassMb, lowRamDevice)));
        builder.setBitmapPool(new LruBitmapPool(
                RecipeImageCachePolicy.bitmapPoolBytes(memoryClassMb, lowRamDevice)));
        builder.setDiskCache(new InternalCacheDiskCacheFactory(
                context, RecipeImageCachePolicy.DISK_CACHE_BYTES));
    }

    @Override
    public boolean isManifestParsingEnabled() {
        return false;
    }
}
