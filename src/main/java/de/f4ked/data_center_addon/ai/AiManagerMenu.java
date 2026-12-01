package de.f4ked.data_center_addon.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;

/** The open AI Manager; no slots, the figures arrive as {@link AiSnapshot}s. */
public class AiManagerMenu extends AbstractContainerMenu {
    private final BlockPos managerPos;
    private final ContainerLevelAccess access;

    public AiManagerMenu(int id, Inventory inventory, BlockPos managerPos) {
        super(AiContent.MENU.get(), id);
        this.managerPos = managerPos.immutable();
        this.access = ContainerLevelAccess.create(inventory.player.level(), this.managerPos);
    }

    public BlockPos managerPos() {
        return managerPos;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return access.evaluate((level, pos) -> level.getBlockState(pos).getBlock() instanceof AiManagerBlock
                && player.canInteractWithBlock(pos, 4.0), true);
    }
}
