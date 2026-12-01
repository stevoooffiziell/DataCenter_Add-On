package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.component.Reliability;
import de.f4ked.data_center_addon.Difficulty;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Random;

/**
 * Part wear and sudden failures: Data Center rolls them for every part of a Rack, Hosting Rack and Mining
 * Rig. A sudden failure is only rolled in the realistic mode ({@link Difficulty#suddenFailures()}), wear
 * not in the relaxed one ({@link Difficulty#wear()}).
 */
@Mixin(value = Reliability.class, remap = false)
public abstract class ReliabilityMixin {
    @Inject(method = "roll(Lnet/minecraft/world/item/ItemStack;FLjava/util/Random;D)Lcom/example/datacenter/component/Reliability$Outcome;",
            at = @At("RETURN"), cancellable = true, require = 0)
    private static void data_center_addon$difficulty(ItemStack stack, float temperature, Random random, double scale,
                                                     CallbackInfoReturnable<Reliability.Outcome> cir) {
        Reliability.Outcome outcome = cir.getReturnValue();
        if (outcome == Reliability.Outcome.NONE) {
            return;
        }
        if (!Difficulty.wear()) {
            cir.setReturnValue(Reliability.Outcome.NONE);
        } else if (outcome == Reliability.Outcome.FAIL && !Difficulty.suddenFailures()) {
            cir.setReturnValue(Reliability.Outcome.NONE);
        }
    }
}
