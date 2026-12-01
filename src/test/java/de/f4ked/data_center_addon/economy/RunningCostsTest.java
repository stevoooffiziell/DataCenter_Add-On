package de.f4ked.data_center_addon.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunningCostsTest {
    @Test
    void theGarageIsFree() {
        assertEquals(0, RunningCosts.staffCents(1, 10, 1));
        assertEquals(0, RunningCosts.spaceCents(1, 1));
    }

    @Test
    void costsGrowWithTheStage() {
        for (int stage = 2; stage <= 5; stage++) {
            assertTrue(RunningCosts.staffCents(stage, 20, 1) > RunningCosts.staffCents(stage - 1, 20, 1), "staff " + stage);
            assertTrue(RunningCosts.spaceCents(stage, 1) > RunningCosts.spaceCents(stage - 1, 1), "space " + stage);
        }
    }

    @Test
    void staffGrowsWithMachinesAndTheSettingScales() {
        assertTrue(RunningCosts.staffCents(3, 30, 1) > RunningCosts.staffCents(3, 10, 1));
        assertEquals(0, RunningCosts.staffCents(4, 30, 0));
        assertEquals(0, RunningCosts.spaceCents(4, 0));
        assertEquals(2 * RunningCosts.spaceCents(3, 1), RunningCosts.spaceCents(3, 2));
    }

    @Test
    void stagesOutsideTheRangeAreClamped() {
        assertEquals(RunningCosts.spaceCents(5, 1), RunningCosts.spaceCents(9, 1));
        assertEquals(0, RunningCosts.spaceCents(0, 1));
    }
}
