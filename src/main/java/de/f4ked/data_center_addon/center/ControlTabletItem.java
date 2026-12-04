package de.f4ked.data_center_addon.center;

import de.f4ked.data_center_addon.progression.Unlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The Control Tablet: opens the Control Center from anywhere, once the company has reached the second
 * expansion stage ({@link Unlocks.Feature#REMOTE}).
 */
public class ControlTabletItem extends Item {
    public ControlTabletItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer server && !Unlocks.denied(server, Unlocks.Feature.REMOTE)) {
            CenterPayloads.open(server, CenterPayloads.Mode.REMOTE);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.data_center_addon.control_tablet.desc").withColor(0xFFA0A8B0));
    }
}
