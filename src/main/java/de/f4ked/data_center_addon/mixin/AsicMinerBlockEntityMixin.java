package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.asic.AsicMinerBlockEntity;
import de.f4ked.data_center_addon.Difficulty;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ready-made miners (ASIC, FPGA) do not age in the relaxed mode ({@link Difficulty#wear()}). */
@Mixin(value = AsicMinerBlockEntity.class, remap = false)
public abstract class AsicMinerBlockEntityMixin {
    @Inject(method = "rollWear", at = @At("HEAD"), cancellable = true, require = 0)
    private void data_center_addon$noWear(float temperature, CallbackInfo ci) {
        if (!Difficulty.wear()) {
            ci.cancel();
        }
    }
}
