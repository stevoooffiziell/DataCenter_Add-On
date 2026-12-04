package de.f4ked.data_center_addon.client.center;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.center.CenterView;
import de.f4ked.data_center_addon.client.ui.Ui;
import de.f4ked.data_center_addon.progression.Stage;
import net.minecraft.network.chat.Component;

/**
 * An area of a branch that moves into the Control Center in a later release (customers and infrastructure in
 * alpha.5, AI and industry in alpha.6): what it will hold, where to find it until then, and, while the company
 * has not reached its stage, the condition to open it.
 */
final class PlannedArea implements Area {
    private final Nav nav;

    PlannedArea(Nav nav) {
        this.nav = nav;
    }

    @Override
    public void render(Ui ui, CenterView view, int x, int y, int w, int h) {
        ui.panel(x, y, w, h);
        int tx = x + 8, tw = w - 16, ty = y + 6;
        String base = "data_center_addon.center.planned." + nav.name().toLowerCase(java.util.Locale.ROOT);
        ty = ui.heading(Component.translatable(nav.key()), x + 6, ty, w - 12);
        if (nav.locked(view.stage())) {
            Stage needed = Stage.of(nav.stage);
            ui.graphics().fill(tx - 2, ty, tx + tw + 2, ty + 1, TechPanel.WARN);
            ty = ui.wrap(Component.translatable("data_center_addon.center.locked", needed.number(),
                    Component.translatable(needed.key())), tx, ty + 4, tw, TechPanel.WARN) + 8;
        }
        ty = ui.wrap(Component.translatable(base + ".what"), tx, ty, tw, TechPanel.TEXT) + 8;
        ty = ui.heading(Component.translatable("data_center_addon.center.planned.until"), x + 6, ty, w - 12);
        ty = ui.wrap(Component.translatable(base + ".now"), tx, ty, tw, TechPanel.TEXT_MUTED) + 8;
        ui.text(Component.translatable("data_center_addon.center.planned.when",
                Component.translatable(base + ".release")), tx, ty, Ui.LOCKED);
    }
}
