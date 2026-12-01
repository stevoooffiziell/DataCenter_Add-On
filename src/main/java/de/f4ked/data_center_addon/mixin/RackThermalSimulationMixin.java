package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.rack.RackThermalSimulation;
import de.f4ked.data_center_addon.Difficulty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Crashes from heat: a machine in its crash zone crashes now and then, which damages a part and costs
 * reputation. Not in the relaxed mode ({@link Difficulty#thermalCrashes()}); heat still throttles there.
 */
@Mixin(value = RackThermalSimulation.class, remap = false)
public abstract class RackThermalSimulationMixin {
    @Inject(method = "crashChance", at = @At("HEAD"), cancellable = true, require = 0)
    private void data_center_addon$noCrash(float a, float b, CallbackInfoReturnable<Float> cir) {
        if (!Difficulty.thermalCrashes()) {
            cir.setReturnValue(0.0f);
        }
    }
}
