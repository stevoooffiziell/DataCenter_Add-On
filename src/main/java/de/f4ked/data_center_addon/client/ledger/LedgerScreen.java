package de.f4ked.data_center_addon.client.ledger;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.core.Money;
import de.f4ked.data_center_addon.economy.Item;
import de.f4ked.data_center_addon.economy.LedgerPayloads;
import de.f4ked.data_center_addon.economy.Statement;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The monthly statements, to look at from anywhere: income, costs and result of the last two years as a chart,
 * below it every month with its lines (click a month to open it). The running month comes first, as it stands
 * so far. Only shows; nothing can be changed here.
 */
public class LedgerScreen extends Screen {
    private static final int W = 420, H = 256, PAD = 10, ROW_H = 12, CHART_H = 64, REFRESH_TICKS = 40;
    private static final int CONTENT_BG = 0x40000000, STRIPE = 0x18FFFFFF, SELECTED = 0x30FFFFFF, PROFIT = 0xFFFFD24A;

    private LedgerPayloads.View view;
    /** Months as listed: the running one first, then the closed ones, newest first. */
    private List<Statement> months = List.of();
    /** The month opened in the list (index into {@link #months}), -1 for none. */
    private int open = 0;
    private int scroll;
    private int ticks;
    private int left, top;
    private final List<int[]> rowHits = new ArrayList<>();
    private final List<int[]> barHits = new ArrayList<>();

    public LedgerScreen(LedgerPayloads.View view) {
        super(Component.translatable("data_center_addon.ledger.title"));
        update(view);
    }

    void update(LedgerPayloads.View view) {
        this.view = view;
        List<Statement> list = new ArrayList<>();
        list.add(view.current());
        list.addAll(view.history());
        this.months = list;
        if (open >= months.size()) {
            open = 0;
        }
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
        left = (width - W) / 2;
        top = (height - H) / 2;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        rowHits.clear();
        barHits.clear();
        int x = left, y = top;
        TechPanel.background(g, x, y, W, H);
        g.drawString(font, title, x + PAD + 2, y + 10, TechPanel.TEXT, true);
        Statement now = view.current();
        String balance = Component.translatable("data_center_addon.ledger.balance", Money.usd(now.balance())).getString();
        if (now.debt() > 0) {
            balance += "  " + Component.translatable("data_center_addon.ledger.debt", Money.usd(now.debt())).getString();
        }
        g.drawString(font, balance, x + W - PAD - 2 - font.width(balance), y + 10, TechPanel.TEXT_MUTED, false);

        int cx = x + PAD, cw = W - 2 * PAD;
        int chartTop = y + 24;
        g.fill(cx, chartTop, cx + cw, chartTop + CHART_H, CONTENT_BG);
        Statement hovered = chart(g, cx + 6, chartTop + 4, cw - 12, CHART_H - 8, mouseX, mouseY);

        int listTop = chartTop + CHART_H + 4, listBottom = y + H - PAD - 12;
        g.fill(cx, listTop, cx + cw, listBottom, CONTENT_BG);
        list(g, cx + 6, listTop + 3, cw - 12, listBottom - 3, mouseX, mouseY);

        Component next = Component.translatable("data_center_addon.ledger.next_costs", Money.usd(view.staff()), Money.usd(view.space()));
        g.drawString(font, next, cx + 2, listBottom + 3, TechPanel.TEXT_MUTED, false);

        if (hovered != null) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(label(hovered, hovered == now)));
            tip.add(Component.translatable("data_center_addon.ledger.income", Money.usd(hovered.income())).withColor(TechPanel.GOOD));
            tip.add(Component.translatable("data_center_addon.ledger.costs", Money.usd(hovered.costs())).withColor(TechPanel.DANGER));
            tip.add(Component.translatable("data_center_addon.ledger.result", Money.usd(hovered.result())).withColor(PROFIT));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderTransparentBackground(g);
    }

    /** Bars per month, oldest left: income up, costs down, the result as a mark. Returns the month under the mouse. */
    private Statement chart(GuiGraphics g, int x, int y, int w, int h, int mouseX, int mouseY) {
        int n = months.size();
        long max = 1;
        for (Statement s : months) {
            max = Math.max(max, Math.max(s.income(), s.costs()));
        }
        int mid = y + h / 2;
        g.fill(x, mid, x + w, mid + 1, TechPanel.OUTLINE);
        int slots = Math.max(n, 12);
        int slot = w / slots, bar = Math.max(2, slot - 3);
        Statement hovered = null;
        for (int i = 0; i < n; i++) {
            Statement s = months.get(n - 1 - i);
            int index = n - 1 - i;
            int bx = x + w - (n - i) * slot + (slot - bar) / 2;
            int up = (int) Math.round((h / 2.0 - 1) * s.income() / max);
            int down = (int) Math.round((h / 2.0 - 1) * s.costs() / max);
            boolean selected = index == open;
            boolean over = mouseX >= bx - 1 && mouseX < bx + bar + 1 && mouseY >= y && mouseY < y + h;
            if (selected || over) {
                g.fill(bx - 1, y, bx + bar + 1, y + h, SELECTED);
            }
            int alpha = index == 0 ? 0x99000000 : 0xFF000000;
            g.fill(bx, mid - up, bx + bar, mid, alpha | (TechPanel.GOOD & 0xFFFFFF));
            g.fill(bx, mid + 1, bx + bar, mid + 1 + down, alpha | (TechPanel.DANGER & 0xFFFFFF));
            int r = mid - (int) Math.round((h / 2.0 - 1) * s.result() / max);
            g.fill(bx - 1, r, bx + bar + 1, r + 1, PROFIT);
            barHits.add(new int[] {bx - 1, y, bar + 2, h, index});
            if (over) {
                hovered = s;
            }
        }
        return hovered;
    }

    /** The months with their totals; the open one with every line. */
    private void list(GuiGraphics g, int x, int y, int w, int bottom, int mouseX, int mouseY) {
        int colResult = x + w, colCosts = colResult - 90, colIncome = colCosts - 90;
        int ty = y;
        rightText(g, Component.translatable("data_center_addon.ledger.col.income").getString(), colIncome, ty, TechPanel.TEXT_MUTED);
        rightText(g, Component.translatable("data_center_addon.ledger.col.costs").getString(), colCosts, ty, TechPanel.TEXT_MUTED);
        rightText(g, Component.translatable("data_center_addon.ledger.col.result").getString(), colResult, ty, TechPanel.TEXT_MUTED);
        ty += ROW_H;
        List<Integer> heights = new ArrayList<>();
        // lay out every row, then draw the visible part
        int total = 0;
        for (int i = 0; i < months.size(); i++) {
            int lines = i == open ? 1 + detailLines(months.get(i)).size() : 1;
            heights.add(lines * ROW_H);
            total += lines * ROW_H;
        }
        int visible = bottom - ty;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total - visible)));
        int cy = ty - scroll;
        g.enableScissor(x - 6, ty, x + w + 6, bottom);
        for (int i = 0; i < months.size(); i++) {
            Statement s = months.get(i);
            int rowTop = cy;
            if (rowTop + heights.get(i) > ty && rowTop < bottom) {
                boolean over = mouseY >= Math.max(rowTop, ty) && mouseY < Math.min(rowTop + ROW_H, bottom)
                        && mouseX >= x - 6 && mouseX < x + w + 6;
                if (i == open || over) {
                    g.fill(x - 4, rowTop - 1, x + w + 4, rowTop + ROW_H - 1, i == open ? SELECTED : STRIPE);
                }
                String arrow = i == open ? "▾ " : "▸ ";
                g.drawString(font, arrow + label(s, i == 0), x, rowTop + 1, i == 0 ? TechPanel.ACCENT : TechPanel.TEXT, false);
                rightText(g, Money.usd(s.income()), colIncome, rowTop + 1, TechPanel.GOOD);
                rightText(g, Money.usd(-s.costs()), colCosts, rowTop + 1, TechPanel.DANGER);
                rightText(g, Money.usd(s.result()), colResult, rowTop + 1, s.result() >= 0 ? PROFIT : TechPanel.DANGER);
                if (i == open) {
                    int ly = rowTop + ROW_H;
                    for (String[] line : detailLines(s)) {
                        g.drawString(font, line[0], x + 14, ly + 1, TechPanel.TEXT_MUTED, false);
                        int color = line[2] == null ? TechPanel.TEXT : line[2].equals("+") ? TechPanel.GOOD : TechPanel.DANGER;
                        rightText(g, line[1], colResult, ly + 1, color);
                        ly += ROW_H;
                    }
                }
                rowHits.add(new int[] {x - 6, Math.max(rowTop, ty), w + 12, Math.min(rowTop + ROW_H, bottom) - Math.max(rowTop, ty), i});
            }
            cy += heights.get(i);
        }
        g.disableScissor();
    }

    /** The lines of a month that are not zero, then balance and debt: text, amount, sign (or null). */
    private List<String[]> detailLines(Statement s) {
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

    private String label(Statement s, boolean running) {
        String month = String.format(Locale.ROOT, "%02d/%04d", s.month(), s.year());
        return running ? Component.translatable("data_center_addon.ledger.running", month).getString() : month;
    }

    private void rightText(GuiGraphics g, String text, int right, int y, int color) {
        g.drawString(font, text, right - font.width(text), y, color, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        for (int[] hit : rowHits) {
            if (mouseX >= hit[0] && mouseX < hit[0] + hit[2] && mouseY >= hit[1] && mouseY < hit[1] + hit[3]) {
                open = open == hit[4] ? -1 : hit[4];
                return true;
            }
        }
        for (int[] hit : barHits) {
            if (mouseX >= hit[0] && mouseX < hit[0] + hit[2] && mouseY >= hit[1] && mouseY < hit[1] + hit[3]) {
                open = hit[4];
                scroll = hit[4] * ROW_H;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) Math.round(scrollY * ROW_H * 2);
        return true;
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
