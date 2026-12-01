package de.f4ked.data_center_addon.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Racks of the same kind and facing stacked on each other form cabinets of up to {@value #MAX_HEIGHT}
 * blocks, counted from the bottom: a column of five is a full cabinet of three with one of two on top.
 * Used for the look of the stack (client) and for AI Pods (server).
 */
public final class RackStack {
    public static final int MAX_HEIGHT = 3;
    private static final int MAX_SEARCH = 48;

    private RackStack() {
    }

    /** Position of the rack in its cabinet (0 = bottom), and the cabinet's height. */
    public record Place(int index, int height) {
        public static final Place SINGLE = new Place(0, 1);

        public boolean full() {
            return height == MAX_HEIGHT;
        }
    }

    public static Place place(BlockGetter level, BlockPos pos, BlockState state) {
        if (!state.hasProperty(HorizontalDirectionalBlock.FACING)) {
            return Place.SINGLE;
        }
        int below = 0;
        while (below < MAX_SEARCH && same(level, pos.below(below + 1), state)) {
            below++;
        }
        int index = below % MAX_HEIGHT;
        int above = 0;
        while (index + above < MAX_HEIGHT - 1 && same(level, pos.above(above + 1), state)) {
            above++;
        }
        return new Place(index, index + 1 + above);
    }

    private static boolean same(BlockGetter level, BlockPos pos, BlockState state) {
        BlockState other = level.getBlockState(pos);
        return other.getBlock() == state.getBlock()
                && other.getValue(HorizontalDirectionalBlock.FACING) == state.getValue(HorizontalDirectionalBlock.FACING);
    }
}
