package de.f4ked.data_center_addon.balance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The balance simulation must reach every stage near its target time (within a third). */
class BalanceSimulationTest {
    private static final double TOLERANCE = 1 / 3.0;

    @Test
    void everyStageNearItsTargetTime() {
        BalanceSimulation.Result r = BalanceSimulation.run(BalanceSimulation.Assumptions.standard());
        for (int stage = 2; stage <= 5; stage++) {
            assertTrue(r.reached(stage), "stage " + stage + " never reached");
            double target = BalanceSimulation.TARGET_HOURS[stage];
            double hours = r.hours(stage);
            assertTrue(Math.abs(hours - target) <= target * TOLERANCE,
                    String.format("stage %d after %.1f h, target %.0f h", stage, hours, target));
        }
    }

    @Test
    void theModelPlayerNeverGoesDeepIntoTheRed() {
        BalanceSimulation.Result r = BalanceSimulation.run(BalanceSimulation.Assumptions.standard());
        assertTrue(r.lowestCash() > -5_000, "lowest cash " + r.lowestCash());
    }

    @Test
    void runningCostsSlowTheCompanyDown() {
        BalanceSimulation.Result with = BalanceSimulation.run(BalanceSimulation.Assumptions.standard());
        BalanceSimulation.Result without = BalanceSimulation.run(BalanceSimulation.Assumptions.standard().withRunningCosts(0));
        assertTrue(without.stageDay()[5] <= with.stageDay()[5]);
    }
}
