// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;

public class PantryUrgencyClassifierUtilTest {

    private final long now = noonPlusDays(0);

    private static long noonPlusDays(int days) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(2026, Calendar.JUNE, 15, 12, 0, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.add(Calendar.DAY_OF_YEAR, days);
        return calendar.getTimeInMillis();
    }

    private PantryUrgencyClassifierUtil.Urgency classifyInDays(int days) {
        long expiry = PantryExpiryUtil.startOfDayMillis(noonPlusDays(days));
        return PantryUrgencyClassifierUtil.classify(
                new PantryItemEntity("Milk", "1L", expiry), now);
    }

    @Test
    public void yesterdayIsExpired() {
        assertEquals(PantryUrgencyClassifierUtil.Urgency.EXPIRED, classifyInDays(-1));
    }

    @Test
    public void todayIsExpiringSoon() {
        assertEquals(PantryUrgencyClassifierUtil.Urgency.EXPIRING_SOON, classifyInDays(0));
    }

    @Test
    public void threeDaysAheadIsExpiringSoon() {
        assertEquals(PantryUrgencyClassifierUtil.Urgency.EXPIRING_SOON, classifyInDays(3));
    }

    @Test
    public void fourDaysAheadIsFresh() {
        assertEquals(PantryUrgencyClassifierUtil.Urgency.FRESH, classifyInDays(4));
    }

    @Test
    public void missingDateOrItemIsNoExpiry() {
        assertEquals(PantryUrgencyClassifierUtil.Urgency.NO_EXPIRY,
                PantryUrgencyClassifierUtil.classify(new PantryItemEntity("Salt", "1kg"), now));
        assertEquals(PantryUrgencyClassifierUtil.Urgency.NO_EXPIRY,
                PantryUrgencyClassifierUtil.classify(null, now));
    }
}