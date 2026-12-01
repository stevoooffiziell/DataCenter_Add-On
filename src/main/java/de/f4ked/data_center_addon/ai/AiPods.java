package de.f4ked.data_center_addon.ai;

import de.f4ked.data_center_addon.block.RackStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * AI Pods: three AI Racks stacked to one full cabinet (same facing, see {@link RackStack}) share their
 * cooling and interconnect, so each of them puts out {@link #BONUS} more accelerator compute. A column of
 * four AI Racks is one pod and a single rack; six are two pods.
 * <p>
 * The bonus is added to the rack's accelerator output in {@code RackBlockEntityMixin}.
 */
public final class AiPods {
    /** Extra accelerator compute of a rack in a pod. */
    public static final double BONUS = 0.10;

    private AiPods() {
    }

    /** Whether the AI Rack at {@code pos} is part of a full cabinet of three. */
    public static boolean inPod(BlockGetter level, BlockPos pos, BlockState state) {
        return RackStack.place(level, pos, state).full();
    }
}
