package de.f4ked.data_center_addon.client.center;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.center.CenterPayloads;
import de.f4ked.data_center_addon.center.CenterView;
import de.f4ked.data_center_addon.client.ui.Scroll;
import de.f4ked.data_center_addon.client.ui.Ui;
import de.f4ked.data_center_addon.core.Notice;
import net.minecraft.network.chat.Component;

import java.time.LocalDate;

/**
 * Every notice of the company, newest first, with the in-world date: stages reached, research done, monthly
 * closes, Ruf lost. Opening the area marks them as seen; the ones that were new stay marked while it is open.
 */
final class NoticesArea implements Area {
    private final Scroll scroll = new Scroll();
    /** How many notices were new when the area was opened. */
    private int fresh;
    /** The view whose new notices were last marked as seen. */
    private CenterView seen;

    @Override
    public void opened(CenterView view) {
        scroll.reset();
        fresh = view.unread();
        seen = view;
        if (view.unread() > 0) {
            CenterClient.act(CenterPayloads.Action.READ_NOTICES, 0);
        }
    }

    @Override
    public void render(Ui ui, CenterView view, int x, int y, int w, int h) {
        if (view != seen) {
            seen = view;
            if (view.unread() > 0) {
                // new ones arrived while the area is open
                fresh = Math.min(view.notices().size(), fresh + view.unread());
                CenterClient.act(CenterPayloads.Action.READ_NOTICES, 0);
            }
        }
        ui.panel(x, y, w, h);
        int tx = x + 6, tw = w - 14;
        int top = ui.heading(Component.translatable("data_center_addon.center.nav.notices"),
                Component.translatable("data_center_addon.center.notices.count", view.notices().size()).getString(), tx, y + 5, tw);
        if (view.notices().isEmpty()) {
            ui.wrap(Component.translatable("data_center_addon.center.notices.none"), tx, top, tw, TechPanel.TEXT_MUTED);
            return;
        }
        int dateW = ui.font.width("00.00.0000") + 8;
        int cy = scroll.begin(ui, x + 2, top, w - 4, y + h - 4 - top);
        int start = cy;
        int index = 0;
        for (Notice notice : view.notices()) {
            Component text = notice.text();
            int rowH = Math.max(Ui.ROW_H, ui.wrapHeight(text, tw - dateW - 6) + 2);
            ui.stripe(tx, cy - 1, tw, rowH, index);
            boolean isNew = index < fresh;
            if (isNew) {
                ui.graphics().fill(tx - 2, cy - 1, tx, cy + rowH - 1, TechPanel.ACCENT);
            }
            ui.text(date(notice.day()), tx + 2, cy + 1, TechPanel.TEXT_MUTED);
            ui.wrap(text, tx + dateW, cy + 1, tw - dateW - 6, isNew ? TechPanel.TEXT : 0xFFC8D0D8);
            cy += rowH;
            index++;
        }
        scroll.end(ui, cy - start);
    }

    /** The in-world date of a notice. */
    static String date(long epochDay) {
        LocalDate date = LocalDate.ofEpochDay(epochDay);
        return Component.translatable("data_center_addon.center.date", String.format("%02d", date.getDayOfMonth()),
                String.format("%02d", date.getMonthValue()), String.valueOf(date.getYear())).getString();
    }

    @Override
    public boolean scrolled(double mouseX, double mouseY, double amount) {
        return scroll.scrolled(mouseX, mouseY, amount);
    }
}
