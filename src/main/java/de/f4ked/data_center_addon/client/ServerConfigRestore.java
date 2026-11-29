package de.f4ked.data_center_addon.client;

import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.ServerConfigSync;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Back to the client's own game settings when it leaves a server ({@link ServerConfigSync}). */
@EventBusSubscriber(modid = Data_center_addon.MODID, value = Dist.CLIENT)
final class ServerConfigRestore {
    private ServerConfigRestore() {
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ServerConfigSync.restore();
    }
}
