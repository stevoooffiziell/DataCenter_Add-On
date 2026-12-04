package de.f4ked.data_center_addon.client.center;

import de.f4ked.data_center_addon.center.CenterPayloads;
import de.f4ked.data_center_addon.center.CenterView;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

/** The client end of the Control Center: opens the screen when the server says so and keeps it fresh. */
public final class CenterClient {
    private CenterClient() {
    }

    /** A view arrived: shown in the open screen, or in a new one if the server opened it. */
    public static void receive(CenterView view, CenterPayloads.Mode mode) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof ControlCenterScreen screen) {
            screen.update(view);
        } else if (mode != CenterPayloads.Mode.UPDATE && mc.screen == null) {
            mc.setScreen(new ControlCenterScreen(view, mode == CenterPayloads.Mode.REMOTE));
        }
    }

    static void ask() {
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(CenterPayloads.Ask.INSTANCE);
        }
    }

    static void act(CenterPayloads.Action action, int arg) {
        if (Minecraft.getInstance().getConnection() != null) {
            PacketDistributor.sendToServer(new CenterPayloads.Act(action, arg));
        }
    }
}
