package de.f4ked.data_center_addon.client.ledger;

import com.mojang.blaze3d.platform.InputConstants;
import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.economy.LedgerPayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The key for the monthly statements (H by default): it asks the server for them and opens {@link LedgerScreen}
 * when they arrive. The screen only shows; it changes nothing.
 */
@EventBusSubscriber(modid = Data_center_addon.MODID, value = Dist.CLIENT)
public final class LedgerClient {
    static final KeyMapping KEY = new KeyMapping("key.data_center_addon.ledger",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.datacenter");

    /** Whether the player asked and the answer is still on its way. */
    private static boolean asked;

    private LedgerClient() {
    }

    @SubscribeEvent
    static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        while (KEY.consumeClick()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.getConnection() != null && mc.screen == null) {
                asked = true;
                PacketDistributor.sendToServer(LedgerPayloads.Request.INSTANCE);
            }
        }
    }

    /** The statements arrived: shown in the open screen, or in a new one if the player asked. */
    public static void receive(LedgerPayloads.View view) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof LedgerScreen screen) {
            screen.update(view);
        } else if (asked && mc.screen == null) {
            mc.setScreen(new LedgerScreen(view));
        }
        asked = false;
    }

    /** Asks again, e.g. while the screen is open. */
    static void refresh() {
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(LedgerPayloads.Request.INSTANCE);
        }
    }
}
