package de.f4ked.data_center_addon.client.ledger;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.client.ui.Scroll;
import de.f4ked.data_center_addon.client.ui.Ui;
import de.f4ked.data_center_addon.core.Money;
import de.f4ked.data_center_addon.economy.Item;
import de.f4ked.data_center_addon.economy.LedgerPayloads;
import de.f4ked.data_center_addon.economy.Statement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The monthly statements as a piece of UI: income, costs and result of the last two years as a chart, below it
 * every month with its lines (click a month or its bar to open it). The running month comes first, as it stands
 * so far. Shown by the history key ({@link LedgerScreen}) and in the Control Center's overview.
 */
public final class LedgerPanel {
    private static final int CHART_H = 64, ROW_H = Ui.ROW_H;

    /** Months as listed: the running one first, then the closed ones, newest first. */
    private List<Statement> months = List.of();
    /** The month opened in the list (index into {@link #months}), -1 for none. */
    private int open = 0;
    private final Scroll scroll = new Scroll();

    public void update(LedgerPayloads.View view) {
        List<Statement> list = new ArrayList<>();
        list.add(view.current());
        list.addAll(view.history());
        this.months = list;
        if (open >= months.size()) {
            open = 0;
        }
    }

    /** Draws chart and list into the rectangle. */
    public void render(Ui ui, int x, int y, int w, int h) {
        ui.panel(x, y, w, CHART_H);
        chart(ui, x + 6, y + 4, w - 12, CHART_H - 8);
        int listTop = y + CHART_H + 4;
        ui.panel(x, listTop, w, y + h - listTop);
        list(ui, x + 6, listTop + 3, w - 12, y + h - 3);
    }

    public boolean scrolled(double mouseX, double mouseY, double amount) {
        return scroll.scrolled(mouseX, mouseY, amount);
    }

    /** Bars per month, oldest left: income up, costs down, the result as a mark. */
    private void chart(Ui ui, int x, int y, int w, int h) {
        GuiGraphics g = ui.graphics();
        int n = months.size();
        long max = 1;
        for (Statement s : months) {
            max = Math.max(max, Math.max(s.income(), s.costs()));
        }
        int mid = y + h / 2;
        g.fill(x, mid, x + w, mid + 1, TechPanel.OUTLINE);
        int slots = Math.max(n, 12);
        int slot = Math.max(3, w / slots), bar = Math.max(2, slot - 3);
        for (int i = 0; i < n; i++) {
            int index = n - 1 - i;
            Statement s = months.get(index);
            int bx = x + w - (n - i) * slot + (slot - bar) / 2;
            if (bx < x) {
                continue;
            }
            int up = (int) Math.round((h / 2.0 - 1) * s.income() / max);
            int down = (int) Math.round((h / 2.0 - 1) * s.costs() / max);
            if (index == open || ui.hover(bx - 1, y, bar + 2, h)) {
                g.fill(bx - 1, y, bx + bar + 1, y + h, Ui.SELECTED);
            }
            int alpha = index == 0 ? 0x99000000 : 0xFF000000;
            g.fill(bx, mid - up, bx + bar, mid, alpha | (TechPanel.GOOD & 0xFFFFFF));
            g.fill(bx, mid + 1, bx + bar, mid + 1 + down, alpha | (TechPanel.DANGER & 0xFFFFFF));
            int r = mid - (int) Math.round((h / 2.0 - 1) * s.result() / max);
            g.fill(bx - 1, r, bx + bar + 1, r + 1, Ui.PROFIT);
            ui.onClick(bx - 1, y, bar + 2, h, () -> {
                open = index;
                scroll.reset();
            });
            ui.tip(bx - 1, y, bar + 2, h, List.of(
                    Component.literal(label(s, index == 0)),
                    Component.translatable("data_center_addon.ledger.income", Money.usd(s.income())).withColor(TechPanel.GOOD),
                    Component.translatable("data_center_addon.ledger.costs", Money.usd(s.costs())).withColor(TechPanel.DANGER),
                    Component.translatable("data_center_addon.ledger.result", Money.usd(s.result())).withColor(Ui.PROFIT)));
        }
    }

    /** The months with their totals; the open one with every line. */
    private void list(Ui ui, int x, int y, int w, int bottom) {
        int colResult = x + w - 4, colCosts = colResult - 80, colIncome = colCosts - 80;
        ui.right(Component.translatable("data_center_addon.ledger.col.income").getString(), colIncome, y, TechPanel.TEXT_MUTED);
        ui.right(Component.translatable("data_center_addon.ledger.col.costs").getString(), colCosts, y, TechPanel.TEXT_MUTED);
        ui.right(Component.translatable("data_center_addon.ledger.col.result").getString(), colResult, y, TechPanel.TEXT_MUTED);
        int top = y + ROW_H;
        int cy = scroll.begin(ui, x - 4, top, w + 8, bottom - top);
        int start = cy;
        GuiGraphics g = ui.graphics();
        for (int i = 0; i < months.size(); i++) {
            Statement s = months.get(i);
            boolean opened = i == open;
            boolean over = ui.hover(x - 4, cy - 1, w + 8, ROW_H);
            if (opened || over) {
                g.fill(x - 4, cy - 1, x + w + 4, cy + ROW_H - 1, opened ? Ui.SELECTED : Ui.STRIPE);
            }
            ui.text((opened ? "▾ " : "▸ ") + label(s, i == 0), x, cy + 1, i == 0 ? TechPanel.ACCENT : TechPanel.TEXT);
            ui.right(Money.usd(s.income()), colIncome, cy + 1, TechPanel.GOOD);
            ui.right(Money.usd(-s.costs()), colCosts, cy + 1, TechPanel.DANGER);
            ui.right(Money.usd(s.result()), colResult, cy + 1, s.result() >= 0 ? Ui.PROFIT : TechPanel.DANGER);
            int index = i;
            ui.onClick(x - 4, cy - 1, w + 8, ROW_H, () -> open = open == index ? -1 : index);
            cy += ROW_H;
            if (opened) {
                for (String[] line : detailLines(s)) {
                    ui.text(line[0], x + 14, cy + 1, TechPanel.TEXT_MUTED);
                    int color = line[2] == null ? TechPanel.TEXT : line[2].equals("+") ? TechPanel.GOOD : TechPanel.DANGER;
                    ui.right(line[1], colResult, cy + 1, color);
                    cy += ROW_H;
                }
            }
        }
        scroll.end(ui, cy - start);
    }

    /** The lines of a month that are not zero, then balance and debt: text, amount, sign (or null). */
    private static List<String[]> detailLines(Statement s) {
        List<String[]> lines = new ArrayList<>();
        for (Item item : Item.values()) {
            long c = s.get(item);
            if (c != 0) {
                String name = Component.translatable(item.key()).getString();
                if (!item.result()) {
                    name += " " + Component.translatable("data_center_addon.ledger.not_in_result").getString();
                }
                lines.add(new String[] {name, Money.usd(c), c > 0 ? "+" : "-"});
            }
        }
        if (lines.isEmpty()) {
            lines.add(new String[] {Component.translatable("data_center_addon.ledger.nothing").getString(), "", null});
        }
        lines.add(new String[] {Component.translatable("data_center_addon.ledger.closing_balance").getString(), Money.usd(s.balance()), null});
        if (s.debt() > 0) {
            lines.add(new String[] {Component.translatable("data_center_addon.ledger.closing_debt").getString(), Money.usd(s.debt()), null});
        }
        return lines;
    }

    static String label(Statement s, boolean running) {
        String month = String.format(Locale.ROOT, "%02d/%04d", s.month(), s.year());
        return running ? Component.translatable("data_center_addon.ledger.running", month).getString() : month;
    }
}
