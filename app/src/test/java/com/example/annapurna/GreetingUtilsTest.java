// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import org.junit.Test;
import static org.junit.Assert.*;

public class GreetingUtilsTest {

    @Test
    public void testGetTimeBasedGreetingNotNull() {
        String greeting = GreetingUtils.getTimeBasedGreeting();
        assertNotNull(greeting);
        assertFalse(greeting.isEmpty());
    }

    @Test
    public void testGetTimeBasedGreetingMorningRangeAndBoundary() {
        assertEquals("Late Night Cooking?", GreetingUtils.getTimeBasedGreeting(4));
        assertEquals("Good Morning!", GreetingUtils.getTimeBasedGreeting(5));
        assertEquals("Good Morning!", GreetingUtils.getTimeBasedGreeting(8));
        assertEquals("Good Morning!", GreetingUtils.getTimeBasedGreeting(11));
    }

    @Test
    public void testGetTimeBasedGreetingAfternoonRangeAndBoundary() {
        assertEquals("Good Afternoon!", GreetingUtils.getTimeBasedGreeting(12));
        assertEquals("Good Afternoon!", GreetingUtils.getTimeBasedGreeting(14));
        assertEquals("Good Afternoon!", GreetingUtils.getTimeBasedGreeting(16));
    }

    @Test
    public void testGetTimeBasedGreetingEveningRangeAndBoundary() {
        assertEquals("Good Evening!", GreetingUtils.getTimeBasedGreeting(17));
        assertEquals("Good Evening!", GreetingUtils.getTimeBasedGreeting(19));
        assertEquals("Good Evening!", GreetingUtils.getTimeBasedGreeting(20));
    }

    @Test
    public void testGetTimeBasedGreetingLateNightRangeAndBoundary() {
        assertEquals("Late Night Cooking?", GreetingUtils.getTimeBasedGreeting(21));
        assertEquals("Late Night Cooking?", GreetingUtils.getTimeBasedGreeting(23));
        assertEquals("Late Night Cooking?", GreetingUtils.getTimeBasedGreeting(0));
        assertEquals("Late Night Cooking?", GreetingUtils.getTimeBasedGreeting(3));
    }

    @Test
    public void testGetRandomWelcomeLineNotNull() {
        String line = GreetingUtils.getRandomWelcomeLine();
        assertNotNull(line);
        assertFalse(line.isEmpty());
    }
}
