// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

/** Sorts pantry items into urgency tiers based on their expiry date. */
public final class PantryUrgencyClassifierUtil {

    public enum Urgency {
        EXPIRED,
        EXPIRING_SOON,
        FRESH,
        NO_EXPIRY
    }

    private PantryUrgencyClassifierUtil() {
    }

    public static Urgency classify(PantryItemEntity item, long nowMillis) {
        if (item == null || item.getExpiryDateMillis() == null) {
            return Urgency.NO_EXPIRY;
        }
        if (PantryExpiryUtil.isExpired(item, nowMillis)) {
            return Urgency.EXPIRED;
        }
        if (item.getExpiryDateMillis() <= PantryExpiryUtil.expiryThresholdMillis(nowMillis)) {
            return Urgency.EXPIRING_SOON;
        }
        return Urgency.FRESH;
    }
}