// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PantryExpiryUtilTest {

    private static final long DAY = PantryExpiryUtil.DAY_MILLIS;

    private static PantryItemEntity item(int id, String name, Long expiryMillis) {
        PantryItemEntity item = new PantryItemEntity(name, "In Stock", expiryMillis);
        item.setId(id);
        return item;
    }

    private static long startOfTodayPlusDays(int days) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.add(Calendar.DAY_OF_YEAR, days);
        return calendar.getTimeInMillis();
    }

    @Test
    public void windowIncludesExpiredTodayAndThreeDaysOut() {
        long now = startOfTodayPlusDays(0) + 12 * 60 * 60 * 1000L;
        assertTrue(PantryExpiryUtil.isExpiringSoonOrExpired(item(1, "Milk", startOfTodayPlusDays(-2)), now));
        assertTrue(PantryExpiryUtil.isExpiringSoonOrExpired(item(2, "Curd", startOfTodayPlusDays(0)), now));
        assertTrue(PantryExpiryUtil.isExpiringSoonOrExpired(item(3, "Paneer", startOfTodayPlusDays(3)), now));
        assertFalse(PantryExpiryUtil.isExpiringSoonOrExpired(item(4, "Rice", startOfTodayPlusDays(10)), now));
    }

    @Test
    public void expiryWindowIncludesExactlyThreeDays() {
        long now = Instant.parse("2026-07-01T12:00:00Z").toEpochMilli();
        for (int days = 0; days <= 3; days++) {
            PantryItemEntity milk = item(1, "Milk", now + days * DAY);
            assertTrue("Expiry in " + days + " days", PantryExpiryUtil.isExpiringSoonOrExpired(milk, now));
        }
        PantryItemEntity outside = item(1, "Milk", now + 3 * DAY + 1);
        assertFalse(PantryExpiryUtil.isExpiringSoonOrExpired(outside, now));
    }

    @Test
    public void noExpiryOrUnavailableIsNeverReported() {
        long now = System.currentTimeMillis();
        assertFalse(PantryExpiryUtil.isExpiringSoonOrExpired(item(1, "Salt", null), now));
        PantryItemEntity unavailable = item(2, "Milk", startOfTodayPlusDays(0));
        unavailable.setAvailable(false);
        assertFalse(PantryExpiryUtil.isExpiringSoonOrExpired(unavailable, now));
        assertFalse(PantryExpiryUtil.isExpiringSoonOrExpired(null, now));
    }

    @Test
    public void expiredOnlyAfterExpiryDayPasses() {
        long expiry = startOfTodayPlusDays(0);
        assertFalse(PantryExpiryUtil.isExpired(item(1, "Milk", expiry), expiry + 23 * 60 * 60 * 1000L));
        assertTrue(PantryExpiryUtil.isExpired(item(1, "Milk", expiry), expiry + DAY));
    }

    @Test
    public void selectExpiredKeepsItemsExpiringTodayLaterOrWithoutADate() {
        long now = startOfTodayPlusDays(0) + 12 * 60 * 60 * 1000L;
        List<PantryItemEntity> expired = PantryExpiryUtil.selectExpiredItems(Arrays.asList(
                item(1, "Milk", startOfTodayPlusDays(-1)),
                item(2, "Curd", startOfTodayPlusDays(0)),
                item(3, "Paneer", startOfTodayPlusDays(1)),
                item(4, "Salt", null),
                item(5, "Bread", startOfTodayPlusDays(-10))), now);

        assertEquals(2, expired.size());
        assertEquals("Milk", expired.get(0).getName());
        assertEquals("Bread", expired.get(1).getName());
    }

    @Test
    public void selectExpiredIncludesUnavailableItems() {
        PantryItemEntity usedUp = item(1, "Milk", startOfTodayPlusDays(-1));
        usedUp.setAvailable(false);

        assertEquals(1, PantryExpiryUtil.selectExpiredItems(
                Collections.singletonList(usedUp), System.currentTimeMillis()).size());
    }

    @Test
    public void selectExpiredHandlesNullAndEmptyLists() {
        long now = System.currentTimeMillis();
        assertTrue(PantryExpiryUtil.selectExpiredItems(null, now).isEmpty());
        assertTrue(PantryExpiryUtil.selectExpiredItems(
                Collections.<PantryItemEntity>emptyList(), now).isEmpty());
    }

    @Test
    public void dedupeSkipsAlreadyNotifiedState() {
        long now = startOfTodayPlusDays(0) + 9 * 60 * 60 * 1000L;
        PantryItemEntity milk = item(1, "Milk", startOfTodayPlusDays(1));
        PantryItemEntity curd = item(2, "Curd", startOfTodayPlusDays(2));
        Set<String> notified = new HashSet<>(
                Collections.singletonList(PantryExpiryUtil.notificationSignature(milk, now)));

        List<PantryItemEntity> selected = PantryExpiryUtil.selectItemsToNotify(
                Arrays.asList(milk, curd), now, notified);
        assertEquals(1, selected.size());
        assertEquals("Curd", selected.get(0).getName());

        // A later daily check in the same state still reports nothing new.
        long tomorrow = now + DAY;
        notified.add(PantryExpiryUtil.notificationSignature(curd, now));
        assertTrue(PantryExpiryUtil.selectItemsToNotify(
                Arrays.asList(milk, curd), tomorrow, notified).isEmpty());
    }

    @Test
    public void signatureChangesWhenItemExpiresOrDateIsEdited() {
        long expiry = startOfTodayPlusDays(1);
        PantryItemEntity milk = item(1, "Milk", expiry);
        long soonNow = startOfTodayPlusDays(0);
        long expiredNow = expiry + DAY;
        String soon = PantryExpiryUtil.notificationSignature(milk, soonNow);
        String expired = PantryExpiryUtil.notificationSignature(milk, expiredNow);
        assertFalse(soon.equals(expired));

        milk.setExpiryDateMillis(startOfTodayPlusDays(2));
        assertFalse(soon.equals(PantryExpiryUtil.notificationSignature(milk, soonNow)));
    }

    @Test
    public void retainDropsSignaturesForDeletedOrEditedItems() {
        long now = startOfTodayPlusDays(0);
        PantryItemEntity milk = item(1, "Milk", startOfTodayPlusDays(1));
        Set<String> signatures = new HashSet<>(Arrays.asList(
                PantryExpiryUtil.notificationSignature(milk, now),
                "99:" + startOfTodayPlusDays(1) + ":soon",
                "1:" + startOfTodayPlusDays(5) + ":soon"));

        Set<String> retained = PantryExpiryUtil.retainCurrentSignatures(
                Collections.singletonList(milk), now, signatures);
        assertEquals(1, retained.size());
        assertTrue(retained.contains(PantryExpiryUtil.notificationSignature(milk, now)));
    }

    @Test
    public void nextDailyCheckIsNextNineAm() {
        Calendar before = Calendar.getInstance();
        before.set(Calendar.HOUR_OF_DAY, 8);
        before.set(Calendar.MINUTE, 30);
        before.set(Calendar.SECOND, 0);
        before.set(Calendar.MILLISECOND, 0);
        Calendar expected = (Calendar) before.clone();
        expected.set(Calendar.HOUR_OF_DAY, PantryExpiryUtil.DAILY_CHECK_HOUR);
        expected.set(Calendar.MINUTE, 0);
        assertEquals(expected.getTimeInMillis(),
                PantryExpiryUtil.nextDailyCheckMillis(before.getTimeInMillis()));

        Calendar after = (Calendar) before.clone();
        after.set(Calendar.HOUR_OF_DAY, 10);
        expected.add(Calendar.DAY_OF_YEAR, 1);
        assertEquals(expected.getTimeInMillis(),
                PantryExpiryUtil.nextDailyCheckMillis(after.getTimeInMillis()));
    }

    private static long localMillis(int year, int month, int day, int hour, int minute) {
        Calendar calendar = Calendar.getInstance();
        calendar.clear();
        calendar.set(year, month, day, hour, minute);
        return calendar.getTimeInMillis();
    }

    private static long localMidnight(int year, int month, int day) {
        return localMillis(year, month, day, 0, 0);
    }

    @Test
    public void presetsUseLocalMidnightLateInTheEvening() {
        long now = localMillis(2027, Calendar.JANUARY, 5, 22, 0);
        assertEquals(localMidnight(2027, Calendar.JANUARY, 8),
                PantryExpiryUtil.getPresetExpiryMillis(now, "3_days"));
        assertEquals(localMidnight(2027, Calendar.JANUARY, 12),
                PantryExpiryUtil.getPresetExpiryMillis(now, "1_week"));
        assertEquals(localMidnight(2027, Calendar.FEBRUARY, 5),
                PantryExpiryUtil.getPresetExpiryMillis(now, "1_month"));
    }

    @Test
    public void presetsCrossMonthAndYearEnd() {
        long yearEnd = localMillis(2026, Calendar.DECEMBER, 30, 23, 59);
        assertEquals(localMidnight(2027, Calendar.JANUARY, 2),
                PantryExpiryUtil.getPresetExpiryMillis(yearEnd, "3_days"));
        assertEquals(localMidnight(2027, Calendar.JANUARY, 6),
                PantryExpiryUtil.getPresetExpiryMillis(yearEnd, "1_week"));
        assertEquals(localMidnight(2027, Calendar.JANUARY, 30),
                PantryExpiryUtil.getPresetExpiryMillis(yearEnd, "1_month"));

        // February has no 31st, so one month later is its last day.
        long monthEnd = localMillis(2027, Calendar.JANUARY, 31, 12, 0);
        assertEquals(localMidnight(2027, Calendar.FEBRUARY, 28),
                PantryExpiryUtil.getPresetExpiryMillis(monthEnd, "1_month"));
    }

    @Test
    public void presetsUseLocalMidnightWhenClocksChange() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));

            // Clocks go forward on 14 March 2027, so that day has 23 hours.
            long spring = localMillis(2027, Calendar.MARCH, 12, 23, 30);
            assertEquals(localMidnight(2027, Calendar.MARCH, 15),
                    PantryExpiryUtil.getPresetExpiryMillis(spring, "3_days"));
            assertEquals(localMidnight(2027, Calendar.MARCH, 19),
                    PantryExpiryUtil.getPresetExpiryMillis(spring, "1_week"));
            assertEquals(localMidnight(2027, Calendar.APRIL, 12),
                    PantryExpiryUtil.getPresetExpiryMillis(spring, "1_month"));

            // Clocks go back on 7 November 2027, so that day has 25 hours.
            long autumn = localMillis(2027, Calendar.NOVEMBER, 5, 0, 30);
            assertEquals(localMidnight(2027, Calendar.NOVEMBER, 8),
                    PantryExpiryUtil.getPresetExpiryMillis(autumn, "3_days"));
            assertEquals(localMidnight(2027, Calendar.NOVEMBER, 12),
                    PantryExpiryUtil.getPresetExpiryMillis(autumn, "1_week"));
            assertEquals(localMidnight(2027, Calendar.DECEMBER, 5),
                    PantryExpiryUtil.getPresetExpiryMillis(autumn, "1_month"));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    @Test
    public void presetItemIsReportedByTheMorningCheckThreeDaysBefore() {
        long addedAt = localMillis(2027, Calendar.JANUARY, 5, 18, 0);
        PantryItemEntity milk = item(1, "Milk",
                PantryExpiryUtil.getPresetExpiryMillis(addedAt, "1_week"));

        assertFalse(PantryExpiryUtil.isExpiringSoonOrExpired(
                milk, localMillis(2027, Calendar.JANUARY, 8, 9, 0)));
        assertTrue(PantryExpiryUtil.isExpiringSoonOrExpired(
                milk, localMillis(2027, Calendar.JANUARY, 9, 9, 0)));
    }
}
