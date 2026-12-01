package de.f4ked.data_center_addon.progression;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RatesTest {
    @Test
    void uptimeTargets() {
        assertEquals(100, Rates.rufTarget(1.0), 1e-9);
        assertEquals(90, Rates.rufTarget(0.99), 1e-9);
        assertEquals(0, Rates.rufTarget(0.90), 1e-9);
        assertEquals(0, Rates.rufTarget(0.5), 1e-9);
    }

    @Test
    void rufMovesTowardsTheTargetAndFasterWithResearch() {
        double slow = Rates.rufAfter(10, 100, 10, 1);
        double fast = Rates.rufAfter(10, 100, 10, Research.SERVICE_QUALITY.factor(2));
        assertTrue(slow > 10 && slow < 100);
        assertTrue(fast > slow);
        assertEquals(Rates.rufAfter(Rates.rufAfter(10, 100, 1, 1), 100, 1, 1), Rates.rufAfter(10, 100, 2, 1), 1e-9);
        assertTrue(Rates.rufAfter(90, 0, 5, 1) < 90);
    }

    @Test
    void experience() {
        assertEquals(0, Rates.customerExperience(0));
        assertEquals(5, Rates.customerExperience(100), 1e-9);
        assertEquals(6, Rates.aiJobExperience(1));
        assertEquals(12, Rates.aiJobExperience(16));
    }
}
