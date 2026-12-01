package de.f4ked.data_center_addon.mixin;

import com.example.datacenter.api.AcceleratorHost;
import com.example.datacenter.rack.RackBlockEntity;
import de.f4ked.data_center_addon.ai.AiPods;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.HashMap;
import java.util.Map;

/**
 * AI Pods ({@link AiPods}): an AI Rack in a full cabinet of three offers {@link AiPods#BONUS} more of its
 * accelerator compute to the network. Data Center hands the network the rack's accelerator output of the
 * last tick through the private {@code acceleratorOutput()}; its result is scaled here. Whether the rack is
 * in a pod is looked up once a second.
 * <p>
 * {@code require = 0}: if a Data Center update changes this method, pods stop giving their bonus instead of
 * crashing the game.
 */
@Mixin(value = RackBlockEntity.class, remap = false)
public abstract class RackBlockEntityMixin {
    @Unique
    private static final int data_center_addon$CHECK_TICKS = 20;

    @Unique
    private long data_center_addon$podChecked = Long.MIN_VALUE;
    @Unique
    private boolean data_center_addon$inPod;
    @Unique
    private long data_center_addon$scaledTick = Long.MIN_VALUE;
    @Unique
    private Map<AcceleratorHost, Long> data_center_addon$scaled = Map.of();

    @Shadow
    public abstract boolean isAiRack();

    @Inject(method = "acceleratorOutput", at = @At("RETURN"), cancellable = true, require = 0)
    private void data_center_addon$podBonus(CallbackInfoReturnable<Map<AcceleratorHost, Long>> cir) {
        Map<AcceleratorHost, Long> output = cir.getReturnValue();
        if (output == null || output.isEmpty() || !isAiRack()) {
            return;
        }
        BlockEntity self = (BlockEntity) (Object) this;
        Level level = self.getLevel();
        if (level == null) {
            return;
        }
        long now = level.getGameTime();
        if (now - data_center_addon$podChecked >= data_center_addon$CHECK_TICKS || now < data_center_addon$podChecked) {
            data_center_addon$podChecked = now;
            data_center_addon$inPod = AiPods.inPod(level, self.getBlockPos(), self.getBlockState());
        }
        if (!data_center_addon$inPod) {
            return;
        }
        if (now != data_center_addon$scaledTick) {
            data_center_addon$scaledTick = now;
            Map<AcceleratorHost, Long> scaled = new HashMap<>(output.size());
            output.forEach((host, compute) -> scaled.put(host, Math.round(compute * (1 + AiPods.BONUS))));
            data_center_addon$scaled = scaled;
        }
        cir.setReturnValue(data_center_addon$scaled);
    }
}
