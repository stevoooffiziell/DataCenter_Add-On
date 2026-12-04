package de.f4ked.data_center_addon.client.center;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.center.CenterView;
import de.f4ked.data_center_addon.client.ui.Ui;
import de.f4ked.data_center_addon.core.Money;
import de.f4ked.data_center_addon.progression.Stage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Control Center: the navigation on the left, the chosen area on the right, and the company's four
 * figures (stage, Ruf, experience, money) always in the header. The screen only shows what the server sent
 * ({@link CenterView}) and asks for fresh figures every two seconds; what the player does goes to the server.
 */
public class ControlCenterScreen extends Screen {
    private static final int MAX_W = 500, MAX_H = 300, PAD = 8, HEADER = 24, NAV_W = 100, NAV_ROW = 18, REFRESH_TICKS = 40;

    /** The area last chosen, kept while the game runs. */
    private static Nav chosen = Nav.OVERVIEW;

    private final boolean remote;
    private final Map<Nav, Area> areas = new EnumMap<>(Nav.class);
    private CenterView view;
    private Ui ui;
    private int left, top, w, h;
    private int ticks;

    public ControlCenterScreen(CenterView view, boolean remote) {
        super(Component.translatable("block.data_center_addon.control_center"));
        this.view = view;
        this.remote = remote;
        areas.put(Nav.OVERVIEW, new OverviewArea(this::choose));
        areas.put(Nav.CUSTOMERS, new PlannedArea(Nav.CUSTOMERS));
        areas.put(Nav.INFRASTRUCTURE, new PlannedArea(Nav.INFRASTRUCTURE));
        areas.put(Nav.AI, new PlannedArea(Nav.AI));
        areas.put(Nav.INDUSTRY, new PlannedArea(Nav.INDUSTRY));
        areas.put(Nav.COMPANY, new CompanyArea());
        areas.put(Nav.NOTICES, new NoticesArea());
        areas.get(chosen).opened(view);
    }

    void update(CenterView view) {
        this.view = view;
    }

    void choose(Nav nav) {
        if (nav != chosen) {
            chosen = nav;
            areas.get(nav).opened(view);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (++ticks % REFRESH_TICKS == 0) {
            CenterClient.ask();
        }
    }

    @Override
    protected void init() {
        ui = new Ui(font);
        w = Math.min(MAX_W, width - 16);
        h = Math.min(MAX_H, height - 16);
        left = (width - w) / 2;
        top = (height - h) / 2;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ui.begin(g, mouseX, mouseY);
        TechPanel.background(g, left, top, w, h);
        header(left, top);
        nav(left + PAD, top + HEADER + 2);
        int cx = left + PAD + NAV_W + 6, cy = top + HEADER + 2;
        areas.get(chosen).render(ui, view, cx, cy, left + w - PAD - cx, top + h - PAD - cy);
        ui.finish();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
    }

    /** Title on the left; stage, Ruf, experience and balance on the right. */
    private void header(int x, int y) {
        GuiGraphics g = ui.graphics();
        Component title = remote
                ? this.title.copy().append(Component.translatable("data_center_addon.center.remote").withColor(TechPanel.TEXT_MUTED))
                : this.title;
        g.drawString(font, title, x + PAD + 2, y + 9, TechPanel.TEXT, true);
        Stage stage = Stage.of(view.stage());
        int right = x + w - PAD - 2;
        long balance = view.ledger().current().balance();
        String money = Money.usd(balance);
        right -= font.width(money);
        ui.text(money, right, y + 9, balance >= 0 ? Ui.PROFIT : TechPanel.DANGER);
        right = figure(right, y, Component.translatable("data_center_addon.center.head.experience", view.experience()).getString(),
                TechPanel.VIOLET, Component.translatable("data_center_addon.center.tip.experience"));
        right = figure(right, y, Component.translatable("data_center_addon.center.head.ruf",
                String.format(Locale.ROOT, "%.0f", view.ruf())).getString(), rufColor(view.ruf()),
                Component.translatable("data_center_addon.center.tip.ruf"));
        figure(right, y, Component.translatable("data_center_addon.center.head.stage", stage.number(),
                Component.translatable(stage.key())).getString(), TechPanel.ACCENT,
                Component.translatable("data_center_addon.center.tip.stage"));
        ui.tip(right - font.width(money), y + 6, font.width(money), 12, Component.translatable("data_center_addon.center.tip.balance"));
    }

    /** A figure of the header left of {@code right}; returns the new right edge. */
    private int figure(int right, int y, String text, int color, Component tip) {
        int x = right - 14 - font.width(text);
        ui.text(text, x, y + 9, color);
        ui.tip(x, y + 6, font.width(text), 12, tip);
        return x;
    }

    static int rufColor(double ruf) {
        return ruf >= 70 ? TechPanel.GOOD : ruf >= 40 ? TechPanel.WARN : TechPanel.DANGER;
    }

    /** The entries on the left: the chosen one lit, locked ones grey with their stage, notices with a count. */
    private void nav(int x, int y) {
        GuiGraphics g = ui.graphics();
        ui.panel(x, y, NAV_W, top + h - PAD - y);
        int ry = y + 4;
        for (Nav nav : Nav.values()) {
            if (nav == Nav.COMPANY) {
                // a gap between the branches and the company's own pages
                g.fill(x + 6, ry + 2, x + NAV_W - 6, ry + 3, Ui.STRIPE);
                ry += 6;
            }
            boolean locked = nav.locked(view.stage());
            boolean active = nav == chosen;
            boolean over = ui.hover(x, ry, NAV_W, NAV_ROW);
            if (active || over) {
                g.fill(x, ry, x + NAV_W, ry + NAV_ROW, active ? Ui.SELECTED : Ui.HOVER);
            }
            if (active) {
                g.fill(x, ry, x + 2, ry + NAV_ROW, TechPanel.ACCENT);
            }
            int color = locked ? Ui.LOCKED : active ? TechPanel.TEXT : TechPanel.TEXT_MUTED;
            int textW = NAV_W - 14;
            if (nav == Nav.NOTICES && view.unread() > 0) {
                String count = String.valueOf(view.unread());
                int bw = font.width(count) + 6;
                ui.badge(count, x + NAV_W - 4 - bw, ry + 4, TechPanel.ACCENT, Ui.ON_ACCENT);
                textW -= bw + 2;
            } else if (locked) {
                String stage = Component.translatable("data_center_addon.center.nav.stage", nav.stage).getString();
                ui.right(stage, x + NAV_W - 5, ry + 5, Ui.LOCKED);
                textW -= font.width(stage) + 2;
            }
            ui.text(Component.translatable(nav.key()).getString(), x + 8, ry + 5, textW, color);
            if (locked) {
                Stage needed = Stage.of(nav.stage);
                ui.tip(x, ry, NAV_W, NAV_ROW, List.of(Component.translatable("data_center_addon.center.locked.tip",
                        needed.number(), Component.translatable(needed.key()))));
            }
            ui.onClick(x, ry, NAV_W, NAV_ROW, () -> choose(nav));
            ry += NAV_ROW;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && ui.click(mouseX, mouseY)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return areas.get(chosen).scrolled(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (minecraft != null && minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
