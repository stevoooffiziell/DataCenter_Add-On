package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.incident.Incidents;
import de.f4ked.data_center_addon.Difficulty;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/**
 * Random incidents ({@link Difficulty#incidents()}): grid outages, DDoS attacks, seized fans, coolant
 * leaks, tripped power supplies and software crashes. Outside the realistic mode no new ones start, and
 * the ones still open from before count as dealt with, so switching the mode clears them at once.
 */
@Mixin(value = Incidents.class, remap = false)
public abstract class IncidentsMixin {
    @Inject(method = "enabled", at = @At("HEAD"), cancellable = true, require = 0)
    private static void data_center_addon$enabled(CallbackInfoReturnable<Boolean> cir) {
        if (!Difficulty.incidents()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = {"softwareCrashed", "fanSeized", "coolantLeak", "anyFault"}, at = @At("HEAD"), cancellable = true, require = 0)
    private static void data_center_addon$noFault(Level level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!Difficulty.incidents()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "trippedBay", at = @At("HEAD"), cancellable = true, require = 0)
    private static void data_center_addon$noTrippedBay(Level level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        if (!Difficulty.incidents()) {
            cir.setReturnValue(-1);
        }
    }

    @Inject(method = "gridOutage", at = @At("HEAD"), cancellable = true, require = 0)
    private static void data_center_addon$noGridOutage(Level level, UUID owner, CallbackInfoReturnable<Boolean> cir) {
        if (!Difficulty.incidents()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "hostingFactor", at = @At("HEAD"), cancellable = true, require = 0)
    private static void data_center_addon$noDdos(Level level, UUID owner, CallbackInfoReturnable<Float> cir) {
        if (!Difficulty.incidents()) {
            cir.setReturnValue(1.0f);
        }
    }
}
