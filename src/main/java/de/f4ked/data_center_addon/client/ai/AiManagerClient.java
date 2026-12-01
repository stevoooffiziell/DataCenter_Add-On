package de.f4ked.data_center_addon.client.ai;

import de.f4ked.data_center_addon.Data_center_addon;
import de.f4ked.data_center_addon.ai.AiContent;
import de.f4ked.data_center_addon.ai.AiSnapshot;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.jetbrains.annotations.Nullable;

/** The figures last received for the open AI Manager, and its screen registration. */
@EventBusSubscriber(modid = Data_center_addon.MODID, value = Dist.CLIENT)
public final class AiManagerClient {
    private static BlockPos manager;
    private static AiSnapshot snapshot = AiSnapshot.EMPTY;

    private AiManagerClient() {
    }

    @SubscribeEvent
    static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(AiContent.MENU.get(), AiManagerScreen::new);
    }

    public static void receive(BlockPos managerPos, AiSnapshot received) {
        manager = managerPos;
        snapshot = received;
    }

    /** The snapshot for the given manager, or null until the first arrives. */
    @Nullable
    static AiSnapshot snapshotFor(BlockPos managerPos) {
        return managerPos.equals(manager) ? snapshot : null;
    }
}
