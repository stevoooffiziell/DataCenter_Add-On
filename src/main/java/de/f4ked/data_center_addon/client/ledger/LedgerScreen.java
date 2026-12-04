package de.f4ked.data_center_addon.client.ledger;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.client.ui.Ui;
import de.f4ked.data_center_addon.core.Money;
import de.f4ked.data_center_addon.economy.LedgerPayloads;
import de.f4ked.data_center_addon.economy.Statement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The monthly statements, to look at from anywhere ({@link LedgerPanel} with the balance above and the next
 * close's running costs below). Only shows; nothing can be changed here.
 */
public class LedgerScreen extends Screen {
    private static final int W = 420, H = 256, PAD = 10, REFRESH_TICKS = 40;

    private LedgerPayloads.View view;
    private final LedgerPanel panel = new LedgerPanel();
    private Ui ui;
    private int ticks;
    private int left, top;

    public LedgerScreen(LedgerPayloads.View view) {
        super(Component.translatable("data_center_addon.ledger.title"));
        update(view);
    }

    void update(LedgerPayloads.View view) {
        this.view = view;
        panel.update(view);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (++ticks % REFRESH_TICKS == 0) {
            LedgerClient.refresh();
        }
    }

    @Override
    protected void init() {
        ui = new Ui(font);
        left = (width - W) / 2;
        top = (height - H) / 2;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ui.begin(g, mouseX, mouseY);
        int x = left, y = top;
        TechPanel.background(g, x, y, W, H);
        g.drawString(font, title, x + PAD + 2, y + 10, TechPanel.TEXT, true);
        Statement now = view.current();
        String balance = Component.translatable("data_center_addon.ledger.balance", Money.usd(now.balance())).getString();
        if (now.debt() > 0) {
            balance += "  " + Component.translatable("data_center_addon.ledger.debt", Money.usd(now.debt())).getString();
        }
        ui.right(balance, x + W - PAD - 2, y + 10, TechPanel.TEXT_MUTED);

        int bottom = y + H - PAD - 12;
        panel.render(ui, x + PAD, y + 24, W - 2 * PAD, bottom - y - 24);
        ui.text(Component.translatable("data_center_addon.ledger.next_costs", Money.usd(view.staff()), Money.usd(view.space())),
                x + PAD + 2, bottom + 3, TechPanel.TEXT_MUTED);
        ui.finish();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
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
        return panel.scrolled(mouseX, mouseY, scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (LedgerClient.KEY.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
