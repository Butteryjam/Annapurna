// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

/**
 * Bounded sizes for the Glide caches that back recipe thumbnails.
 *
 * <p>Before this policy the app used Glide's defaults: a 250 MB disk cache
 * and a memory cache and bitmap pool sized from the screen and memory
 * class, with no app-level cap. A large recipe library scrolled for a long
 * time could therefore keep growing both caches well past what 320 px
 * thumbnails need. The caps below scale with the device memory class, are
 * halved on low-RAM devices, and never exceed a fixed ceiling, so memory
 * and disk use stay bounded during long scrolling while recently viewed
 * thumbnails still load offline from the disk cache.
 *
 * <p>This class is pure Java so the sizing rules can be unit tested on the
 * JVM. {@link AnnapurnaGlideModule} applies the sizes to Glide.
 */
public final class RecipeImageCachePolicy {

    /** Edge length, in pixels, that list thumbnails are decoded at. */
    public static final int THUMBNAIL_SIZE_PX = 320;

    /** Bytes in one decoded ARGB_8888 thumbnail at {@link #THUMBNAIL_SIZE_PX}. */
    public static final long THUMBNAIL_BYTES = (long) THUMBNAIL_SIZE_PX * THUMBNAIL_SIZE_PX * 4L;

    static final long BYTES_PER_MB = 1024L * 1024L;

    /** Hard ceiling for the in-memory cache of decoded thumbnails. */
    public static final long MAX_MEMORY_CACHE_BYTES = 32L * BYTES_PER_MB;
    /** Floor so small-memory devices still keep a useful working set. */
    public static final long MIN_MEMORY_CACHE_BYTES = 8L * BYTES_PER_MB;

    /** Hard ceiling for the bitmap pool Glide reuses while scrolling. */
    public static final long MAX_BITMAP_POOL_BYTES = 16L * BYTES_PER_MB;
    public static final long MIN_BITMAP_POOL_BYTES = 4L * BYTES_PER_MB;

    /**
     * Disk cache cap. Glide's default is 250 MB; 100 MB still holds
     * thousands of transformed 320 px thumbnails, so saved recipes keep
     * loading offline without the cache taking a quarter gigabyte.
     */
    public static final long DISK_CACHE_BYTES = 100L * BYTES_PER_MB;

    private RecipeImageCachePolicy() {
    }

    /**
     * Memory cache size for a device: one eighth of its memory class,
     * halved on low-RAM devices, clamped to
     * [{@link #MIN_MEMORY_CACHE_BYTES}, {@link #MAX_MEMORY_CACHE_BYTES}].
     */
    public static long memoryCacheBytes(int memoryClassMb, boolean lowRamDevice) {
        long scaled = scaledBytes(memoryClassMb, 8, lowRamDevice);
        return clamp(scaled, MIN_MEMORY_CACHE_BYTES, MAX_MEMORY_CACHE_BYTES);
    }

    /**
     * Bitmap pool size for a device: one sixteenth of its memory class,
     * halved on low-RAM devices, clamped to
     * [{@link #MIN_BITMAP_POOL_BYTES}, {@link #MAX_BITMAP_POOL_BYTES}].
     */
    public static long bitmapPoolBytes(int memoryClassMb, boolean lowRamDevice) {
        long scaled = scaledBytes(memoryClassMb, 16, lowRamDevice);
        return clamp(scaled, MIN_BITMAP_POOL_BYTES, MAX_BITMAP_POOL_BYTES);
    }

    /**
     * How many decoded thumbnails the memory cache can hold at once on a
     * device. Used for the before/after measurements in tests and reviews.
     */
    public static long thumbnailsInMemoryCache(int memoryClassMb, boolean lowRamDevice) {
        return memoryCacheBytes(memoryClassMb, lowRamDevice) / THUMBNAIL_BYTES;
    }

    private static long scaledBytes(int memoryClassMb, int divisor, boolean lowRamDevice) {
        long memoryClassBytes = Math.max(0, memoryClassMb) * BYTES_PER_MB;
        long scaled = memoryClassBytes / divisor;
        return lowRamDevice ? scaled / 2L : scaled;
    }

    private static long clamp(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }
}
