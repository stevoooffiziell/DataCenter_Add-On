package de.f4ked.data_center_addon.client.hosting;

import de.f4ked.data_center_addon.hosting.HostingSnapshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;

import java.util.function.Supplier;

/** Contracts: the hosting reservations (running ones and offers). */
final class ContractsTab implements ManagerTab {
    private final ReservationsView reservations;

    ContractsTab(Panel panel, Supplier<BlockPos> manager) {
        this.reservations = new ReservationsView(panel, manager);
    }

    @Override
    public void render(GuiGraphics g, HostingSnapshot s, int x, int y, int w, int h) {
        reservations.render(g, s, x, y, w, h);
    }
}
