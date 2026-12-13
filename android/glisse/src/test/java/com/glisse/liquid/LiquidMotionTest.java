package com.glisse.liquid;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiquidMotionTest {
    @Test public void settlesAtDifferentRefreshRates() {
        for (int hz : new int[]{60, 90, 120, 144}) {
            LiquidMotion m = new LiquidMotion();
            m.aim(3f, false, false);
            float peak = 0f;
            boolean moving = true;
            for (int i = 0; i < hz && moving; i++) {
                moving = m.advance(1f / hz);
                peak = Math.max(peak, m.position());
                assertTrue(m.stretch() >= -0.10f && m.stretch() <= 0.34f);
            }
            assertTrue(peak > 3f && peak < 3.15f);
            assertFalse(moving);
            assertEquals(3f, m.position(), 0f);
            assertEquals(0f, m.stretch(), 0f);
        }
    }

    @Test public void reversingPreservesMomentumAndReleaseSettles() {
        LiquidMotion m = new LiquidMotion();
        m.aim(2f, true, true);
        m.advance(0.02f);
        float speed = m.velocity();
        assertTrue(speed > 0f && m.stretch() > 0f);
        m.aim(0f, true, true);
        assertEquals(speed, m.velocity(), 0f);
        m.advance(0.025f);
        assertTrue(m.velocity() < 0f);
        m.advance(0.5f);
        assertTrue(Float.isFinite(m.position()));
        m.aim(0f, false, false);
        for (int i = 0; i < 120; i++) m.advance(1f / 120);
        assertFalse(m.advance(1f / 120));
        assertEquals(0f, m.position(), 0f);
        assertEquals(0f, m.lift(), 0f);
    }

    @Test public void stationaryPressStopsAndSnapClearsVelocity() {
        LiquidMotion m = new LiquidMotion();
        m.aim(1.5f, true, true);
        for (int i = 0; i < 60; i++) m.advance(1f / 60);
        assertFalse(m.advance(1f / 60));
        assertEquals(1f, m.lift(), 0f);
        m.aim(0f, false, false);
        m.snap();
        assertEquals(0f, m.velocity(), 0f);
        assertFalse(m.advance(0.016f));
    }
}
