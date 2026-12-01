package de.f4ked.data_center_addon.progression;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StageTest {
    @Test
    void everyStageButTheLastHasGoals() {
        for (Stage stage : Stage.values()) {
            assertEquals(stage.last(), stage.goals.isEmpty(), stage.name());
        }
    }

    @Test
    void rufGoalsAndCapsRise() {
        double ruf = 0;
        int cap = 0;
        for (Stage stage : Stage.values()) {
            assertTrue(stage.reputationCap >= cap, stage.name());
            cap = stage.reputationCap;
            for (Goal goal : stage.goals) {
                if (goal.kind() == Goal.Kind.RUF) {
                    assertTrue(goal.target() > ruf, stage.name());
                    ruf = goal.target();
                }
            }
        }
    }

    @Test
    void numbersAndLookup() {
        assertEquals(Stage.GARAGE, Stage.of(0));
        assertEquals(Stage.HYPERSCALER, Stage.of(99));
        assertEquals(3, Stage.DATA_CENTER.number());
        assertFalse(Stage.CAMPUS.last());
    }

    @Test
    void researchCostsGrowWithTheSquareOfTheLevel() {
        for (Research r : Research.values()) {
            assertEquals(4 * r.experience(1), r.experience(2), r.name());
            assertEquals(4 * r.baseCents(1), r.baseCents(2), r.name());
            assertTrue(r.stage >= 1 && r.stage <= 5, r.name());
        }
    }
}
