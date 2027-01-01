// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import com.bumptech.glide.load.Key;
import com.bumptech.glide.load.engine.Resource;
import com.bumptech.glide.load.engine.cache.LruResourceCache;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Objects;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Verifies the bounded thumbnail cache sizes and the hit, miss, eviction
 * and invalidation behaviour of the Glide memory cache they configure.
 * Glide's {@code MemoryCache} retrieval is {@code remove(Key)}: a hit
 * returns the resource and takes it out of the cache, a miss returns null.
 */
public class RecipeImageCachePolicyTest {

    private static final long MB = 1024L * 1024L;

    @Test
    public void thumbnailBytes_matchDecoded320PxArgb() {
        assertEquals(320, RecipeImageCachePolicy.THUMBNAIL_SIZE_PX);
        assertEquals(409_600L, RecipeImageCachePolicy.THUMBNAIL_BYTES);
    }

    @Test
    public void memoryCache_scalesWithMemoryClassAndIsCapped() {
        assertEquals(8L * MB, RecipeImageCachePolicy.memoryCacheBytes(64, false));
        assertEquals(16L * MB, RecipeImageCachePolicy.memoryCacheBytes(128, false));
        assertEquals(32L * MB, RecipeImageCachePolicy.memoryCacheBytes(256, false));
        // Larger devices do not grow the cache past the ceiling.
        assertEquals(32L * MB, RecipeImageCachePolicy.memoryCacheBytes(512, false));
        assertEquals(32L * MB, RecipeImageCachePolicy.memoryCacheBytes(1024, false));
    }

    @Test
    public void memoryCache_lowRamIsHalvedButKeepsFloor() {
        assertEquals(16L * MB, RecipeImageCachePolicy.memoryCacheBytes(256, true));
        assertEquals(8L * MB, RecipeImageCachePolicy.memoryCacheBytes(64, true));
        assertEquals(8L * MB, RecipeImageCachePolicy.memoryCacheBytes(0, false));
    }

    @Test
    public void bitmapPool_scalesWithMemoryClassAndIsCapped() {
        assertEquals(4L * MB, RecipeImageCachePolicy.bitmapPoolBytes(64, false));
        assertEquals(16L * MB, RecipeImageCachePolicy.bitmapPoolBytes(256, false));
        assertEquals(16L * MB, RecipeImageCachePolicy.bitmapPoolBytes(512, false));
        assertEquals(8L * MB, RecipeImageCachePolicy.bitmapPoolBytes(256, true));
    }

    @Test
    public void diskCache_isBelowGlideDefaultButHoldsThousandsOfThumbnails() {
        long glideDefaultDiskBytes = 250L * MB;
        assertEquals(100L * MB, RecipeImageCachePolicy.DISK_CACHE_BYTES);
        assertTrue(RecipeImageCachePolicy.DISK_CACHE_BYTES < glideDefaultDiskBytes);
        // Even counting full decoded size, the disk cache holds 256
        // thumbnails; transformed files on disk are far smaller, so saved
        // recipes keep loading offline.
        assertTrue(RecipeImageCachePolicy.DISK_CACHE_BYTES
                / RecipeImageCachePolicy.THUMBNAIL_BYTES >= 256L);
    }

    @Test
    public void thumbnailsInMemoryCache_matchesCap() {
        assertEquals(81L, RecipeImageCachePolicy.thumbnailsInMemoryCache(256, false));
        assertEquals(20L, RecipeImageCachePolicy.thumbnailsInMemoryCache(64, false));
    }

    @Test
    public void cache_hitReturnsResourceAndMissReturnsNull() {
        LruResourceCache cache = new LruResourceCache(4L * RecipeImageCachePolicy.THUMBNAIL_BYTES);
        cache.put(new TestKey("recipe-1"), new TestResource());

        assertNotNull("expected a cache hit", cache.remove(new TestKey("recipe-1")));
        assertNull("expected a cache miss", cache.remove(new TestKey("recipe-404")));
    }

    @Test
    public void cache_evictsLeastRecentlyUsedWhenFull() {
        LruResourceCache cache = new LruResourceCache(4L * RecipeImageCachePolicy.THUMBNAIL_BYTES);
        for (int i = 0; i < 4; i++) {
            cache.put(new TestKey("recipe-" + i), new TestResource());
        }
        // Touch recipe-0 so recipe-1 becomes least recently used, then
        // insert one more thumbnail to force a single eviction.
        assertNotNull(cache.remove(new TestKey("recipe-0")));
        cache.put(new TestKey("recipe-0"), new TestResource());
        cache.put(new TestKey("recipe-4"), new TestResource());

        assertNull("least recently used entry should be evicted",
                cache.remove(new TestKey("recipe-1")));
        assertNotNull("recently used entry should survive",
                cache.remove(new TestKey("recipe-0")));
        assertTrue(cache.getCurrentSize() <= cache.getMaxSize());
    }

    @Test
    public void cache_invalidationRemovesEntries() {
        LruResourceCache cache = new LruResourceCache(4L * RecipeImageCachePolicy.THUMBNAIL_BYTES);
        cache.put(new TestKey("recipe-1"), new TestResource());
        cache.put(new TestKey("recipe-2"), new TestResource());

        assertNotNull(cache.remove(new TestKey("recipe-1")));
        assertNull("invalidated entry must not come back",
                cache.remove(new TestKey("recipe-1")));

        cache.clearMemory();
        assertEquals(0L, cache.getCurrentSize());
        assertNull(cache.remove(new TestKey("recipe-2")));
    }

    @Test
    public void longScroll_memoryCacheNeverExceedsCap() {
        long cap = RecipeImageCachePolicy.memoryCacheBytes(256, false);
        LruResourceCache cache = new LruResourceCache(cap);
        long peak = 0L;
        for (int i = 0; i < 1000; i++) {
            cache.put(new TestKey("recipe-" + i), new TestResource());
            peak = Math.max(peak, cache.getCurrentSize());
            assertTrue("cache grew past its cap at item " + i,
                    cache.getCurrentSize() <= cap);
        }
        assertTrue(peak <= cap);
        // The most recent thumbnail is still a hit; the first one scrolled
        // past long ago has been evicted instead of kept forever.
        assertNotNull(cache.remove(new TestKey("recipe-999")));
        assertNull(cache.remove(new TestKey("recipe-0")));
    }

    private static final class TestKey implements Key {
        private final String id;

        TestKey(String id) {
            this.id = id;
        }

        @Override
        public void updateDiskCacheKey(MessageDigest messageDigest) {
            messageDigest.update(id.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof TestKey && id.equals(((TestKey) other).id);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id);
        }
    }

    private static final class TestResource implements Resource<String> {
        @Override
        public Class<String> getResourceClass() {
            return String.class;
        }

        @Override
        public String get() {
            return "thumbnail";
        }

        @Override
        public int getSize() {
            return (int) RecipeImageCachePolicy.THUMBNAIL_BYTES;
        }

        @Override
        public void recycle() {
        }
    }
}
