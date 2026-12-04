package de.f4ked.data_center_addon.progression;

import de.f4ked.data_center_addon.core.Accounts;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/**
 * What an expansion stage unlocks. A block of a locked branch still places and keeps running what it was given,
 * but its menu does not open before the company reaches the stage. Players in creative mode are never stopped.
 */
public final class Unlocks {
    private Unlocks() {
    }

    public enum Feature {
        /** Purchase Terminal, Hardware Fab and the factory machines: industry starts small. */
        INDUSTRY(2),
        /** Factory Manager and Chip Fab: industry as a full branch. */
        FULL_INDUSTRY(3),
        /** The AI Manager. */
        AI(3),
        /** The Control Tablet: the Control Center from anywhere. */
        REMOTE(2);

        public final int stage;

        Feature(int stage) {
            this.stage = stage;
        }

        public String key() {
            return "data_center_addon.unlock." + name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * True (and the player is told why) when the player's company has not reached the feature's stage yet.
     * Only decides on the server; on the client it is always false.
     */
    public static boolean denied(Player player, Feature feature) {
        if (!(player instanceof ServerPlayer server) || server.isCreative()) {
            return false;
        }
        int stage = Accounts.of(server).stage();
        if (stage >= feature.stage) {
            return false;
        }
        Stage needed = Stage.of(feature.stage);
        server.displayClientMessage(Component.translatable("data_center_addon.unlock.locked",
                Component.translatable(feature.key()), needed.number(), Component.translatable(needed.key()))
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }
}
