package de.f4ked.data_center_addon.client.industry;

import com.example.datacenter.client.screen.GuiText;
import com.example.datacenter.client.screen.TechPanel;
import com.example.datacenter.client.screen.TechPanelScreen;
import de.f4ked.data_center_addon.industry.Product;
import de.f4ked.data_center_addon.industry.SalesTerminalBlockEntity;
import de.f4ked.data_center_addon.industry.SalesTerminalMenu;
import de.f4ked.data_center_addon.industry.market.MarketSnapshot;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Sales Terminal screen: on the left two pages, the factory products (price now, demand) and the
 * commodity market (price now, change since yesterday, the last days, saturation); on the right the inbox
 * and the player's inventory; the revenue at the top.
 */
public class SalesTerminalScreen extends TechPanelScreen<SalesTerminalMenu> {
    private static final int W = 478, H = 222;
    private static final int TABLE_X = 10, TABLE_W = 284, HEADER_Y = 34, ROW_Y = 47, ROW_H = 15;
    private static final int COL_PRICE = 140, COL_DEMAND = 196;
    /** Market page columns. */
    private static final int M_PRICE = 118, M_CHANGE = 164, M_TREND = 204, TREND_W = 42, M_DEMAND = 254;
    private static final int MARKET_ROWS = (H - 10 - ROW_Y) / ROW_H;
    private static final int TAB_Y = 18, TAB_H = 12;

    /** Whether the market page is open; kept while the game runs. */
    private static boolean marketPage;
    private int scroll;

    private List<Component> tooltip;

    public SalesTerminalScreen(SalesTerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = W;
        this.imageHeight = H;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (tooltip != null && (hoveredSlot == null || !hoveredSlot.hasItem())) {
            g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ tabs

    private String tabLabel(boolean market) {
        return Component.translatable(market ? "data_center_addon.market.tab" : "data_center_addon.industry.sales.tab").getString();
    }

    private int tabWidth() {
        return Math.max(font.width(tabLabel(false)), font.width(tabLabel(true))) + 12;
    }

    /** Left edge of a tab, relative to the screen. */
    private int tabX(boolean market) {
        int tw = tabWidth();
        int right = TABLE_X + TABLE_W;
        return market ? right - tw : right - 2 * tw - 4;
    }

    private void tab(GuiGraphics g, boolean market, int mouseX, int mouseY) {
        int x = leftPos + tabX(market), y = topPos + TAB_Y, w = tabWidth();
        boolean active = market == marketPage;
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + TAB_H;
        g.fill(x, y, x + w, y + TAB_H, active ? 0x605AB0E0 : hover ? 0x30FFFFFF : 0x18FFFFFF);
        g.fill(x, y + TAB_H - 1, x + w, y + TAB_H, active ? TechPanel.ACCENT : 0x305AB0E0);
        String label = tabLabel(market);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 2, active ? TechPanel.TEXT : TechPanel.TEXT_MUTED, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (boolean market : new boolean[]{false, true}) {
                int x = leftPos + tabX(market), y = topPos + TAB_Y;
                if (mouseX >= x && mouseX < x + tabWidth() && mouseY >= y && mouseY < y + TAB_H) {
                    marketPage = market;
                    scroll = 0;
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (marketPage && mouseX < leftPos + TABLE_X + TABLE_W + 4) {
            int rows = ClientMarket.snapshot().rows().size();
            scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, rows - MARKET_ROWS));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // ------------------------------------------------------------------ background

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        tooltip = null;
        int x = leftPos, y = topPos;
        TechPanel.background(g, x, y, W, H);
        g.drawString(font, title, x + 10, y + 8, TechPanel.TEXT, true);
        String revenue = Component.translatable("data_center_addon.industry.sales.revenue", GuiText.compactUsd(menu.revenueCents()))
                .getString();
        g.drawString(font, revenue, x + 10, y + 20, TechPanel.GOOD, false);
        tab(g, false, mouseX, mouseY);
        tab(g, true, mouseX, mouseY);

        if (marketPage) {
            renderMarket(g, x + TABLE_X, y, mouseX, mouseY);
        } else {
            renderProducts(g, x + TABLE_X, y, mouseX, mouseY);
        }
        g.fill(x + TABLE_X + TABLE_W + 5, y + HEADER_Y, x + TABLE_X + TABLE_W + 6, y + H - 10, 0x605AB0E0);

        g.drawString(font, Component.translatable("data_center_addon.industry.sales.inbox"), x + SalesTerminalMenu.INV_X,
                y + SalesTerminalMenu.INBOX_Y - 11, TechPanel.ACCENT, false);
        g.drawString(font, playerInventoryTitle, x + SalesTerminalMenu.INV_X, y + SalesTerminalMenu.INV_Y - 11, TechPanel.ACCENT, false);
        for (Slot slot : menu.slots) {
            TechPanel.slot(g, x + slot.x - 1, y + slot.y - 1, slot.index < SalesTerminalBlockEntity.SLOTS ? TechPanel.INPUT
                    : TechPanel.SLOT_BG);
        }
        int hx = x + SalesTerminalMenu.INBOX_X + 3 * 18 + 8;
        int hyNote = y + SalesTerminalMenu.INBOX_Y + 4;
        for (FormattedCharSequence line : font.split(Component.translatable("data_center_addon.industry.sales.note"), x + W - 10 - hx)) {
            g.drawString(font, line, hx, hyNote, TechPanel.TEXT_MUTED, false);
            hyNote += 10;
        }
    }

    private void header(GuiGraphics g, int tx, int hy, String key, int col) {
        g.drawString(font, Component.translatable(key), tx + col, hy, TechPanel.ACCENT, false);
    }

    private void icon(GuiGraphics g, ItemStack stack, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(x + 2, y - 1, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    private static boolean over(int mouseX, int mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + TABLE_W && mouseY >= y - 2 && mouseY < y + ROW_H - 2;
    }

    // ------------------------------------------------------------------ factory products

    private void renderProducts(GuiGraphics g, int tx, int y, int mouseX, int mouseY) {
        int hy = y + HEADER_Y;
        header(g, tx, hy, "data_center_addon.industry.column.product", 20);
        header(g, tx, hy, "data_center_addon.industry.column.price", COL_PRICE);
        header(g, tx, hy, "data_center_addon.industry.column.demand", COL_DEMAND);
        g.fill(tx, hy + 10, tx + TABLE_W, hy + 11, 0x605AB0E0);
        Product[] all = Product.values();
        for (int i = 0; i < all.length; i++) {
            productRow(g, all[i], tx, y + ROW_Y + i * ROW_H, i, mouseX, mouseY);
        }
    }

    /** One product: icon (half size), name, price now, demand bar. */
    private void productRow(GuiGraphics g, Product p, int x, int y, int index, int mouseX, int mouseY) {
        if (index % 2 == 1) {
            g.fill(x - 2, y - 2, x + TABLE_W + 2, y + ROW_H - 2, 0x14FFFFFF);
        }
        ItemStack stack = new ItemStack(p.item());
        icon(g, stack, x, y);
        g.drawString(font, GuiText.fit(font, stack.getHoverName().getString(), COL_PRICE - 26), x + 20, y + 2, TechPanel.TEXT, false);
        g.drawString(font, GuiText.compactUsd(menu.priceCents(p)), x + COL_PRICE, y + 2, TechPanel.GOOD, false);
        float demand = menu.demand(p);
        int bw = TABLE_W - COL_DEMAND - 34;
        TechPanel.bar(g, x + COL_DEMAND, y + 2, bw, 8, demand, demand > 0.8f ? TechPanel.GOOD : demand > 0.5f ? TechPanel.WARN
                : TechPanel.DANGER);
        g.drawString(font, Math.round(demand * 100) + "%", x + COL_DEMAND + bw + 4, y + 2, TechPanel.TEXT_MUTED, false);
        if (over(mouseX, mouseY, x, y)) {
            tooltip = List.of(stack.getHoverName(),
                    Component.translatable("data_center_addon.industry.sales.price", GuiText.compactUsd(menu.priceCents(p)),
                            Math.round(demand * 100)).withStyle(ChatFormatting.GRAY),
                    Component.translatable("data_center_addon.industry.sales.demand.tip").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    // ------------------------------------------------------------------ commodity market

    private void renderMarket(GuiGraphics g, int tx, int y, int mouseX, int mouseY) {
        int hy = y + HEADER_Y;
        header(g, tx, hy, "data_center_addon.market.column.good", 20);
        header(g, tx, hy, "data_center_addon.industry.column.price", M_PRICE);
        header(g, tx, hy, "data_center_addon.market.column.change", M_CHANGE);
        header(g, tx, hy, "data_center_addon.market.column.trend", M_TREND);
        header(g, tx, hy, "data_center_addon.industry.column.demand", M_DEMAND);
        g.fill(tx, hy + 10, tx + TABLE_W, hy + 11, 0x605AB0E0);

        MarketSnapshot market = ClientMarket.snapshot();
        if (market == MarketSnapshot.EMPTY) {
            return; // nothing from the server yet
        }
        List<MarketSnapshot.Row> rows = market.rows();
        if (!market.enabled() || rows.isEmpty()) {
            String key = market.enabled() ? "data_center_addon.market.empty" : "data_center_addon.market.disabled";
            int ty = y + ROW_Y;
            for (FormattedCharSequence line : font.split(Component.translatable(key), TABLE_W)) {
                g.drawString(font, line, tx, ty, TechPanel.TEXT_MUTED, false);
                ty += 10;
            }
            return;
        }
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - MARKET_ROWS));
        for (int i = 0; i < MARKET_ROWS && scroll + i < rows.size(); i++) {
            marketRow(g, rows.get(scroll + i), tx, y + ROW_Y + i * ROW_H, scroll + i, mouseX, mouseY);
        }
        if (rows.size() > MARKET_ROWS) {
            int trackY = y + ROW_Y - 2, trackH = MARKET_ROWS * ROW_H;
            int thumbH = Math.max(8, trackH * MARKET_ROWS / rows.size());
            int thumbY = trackY + (trackH - thumbH) * scroll / Math.max(1, rows.size() - MARKET_ROWS);
            g.fill(tx + TABLE_W + 1, trackY, tx + TABLE_W + 3, trackY + trackH, 0x20FFFFFF);
            g.fill(tx + TABLE_W + 1, thumbY, tx + TABLE_W + 3, thumbY + thumbH, 0x905AB0E0);
        }
    }

    private static int changeColor(float change) {
        return change > 0.005f ? TechPanel.GOOD : change < -0.005f ? TechPanel.DANGER : TechPanel.TEXT_MUTED;
    }

    private static String percent(float change) {
        int pct = Math.round(change * 100);
        return pct > 0 ? "▲ " + pct + "%" : pct < 0 ? "▼ " + -pct + "%" : "± 0%";
    }

    /** One good: icon, name, price now, change since yesterday, the last days, saturation. */
    private void marketRow(GuiGraphics g, MarketSnapshot.Row row, int x, int y, int index, int mouseX, int mouseY) {
        if (index % 2 == 1) {
            g.fill(x - 2, y - 2, x + TABLE_W + 2, y + ROW_H - 2, 0x14FFFFFF);
        }
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(row.item()));
        icon(g, stack, x, y);
        g.drawString(font, GuiText.fit(font, stack.getHoverName().getString(), M_PRICE - 24), x + 20, y + 2, TechPanel.TEXT, false);
        int priceColor = row.factor() >= 1.25f ? TechPanel.GOOD : row.factor() <= 0.8f ? TechPanel.WARN : TechPanel.TEXT;
        g.drawString(font, GuiText.compactUsd(row.priceCents()), x + M_PRICE, y + 2, priceColor, false);
        g.drawString(font, percent(row.change()), x + M_CHANGE, y + 2, changeColor(row.change()), false);
        trend(g, row.history(), x + M_TREND, y, TREND_W, ROW_H - 4);
        float demand = row.demand();
        g.drawString(font, Math.round(demand * 100) + "%", x + M_DEMAND, y + 2,
                demand > 0.8f ? TechPanel.GOOD : demand > 0.5f ? TechPanel.WARN : TechPanel.DANGER, false);
        if (over(mouseX, mouseY, x, y)) {
            tooltip = marketTooltip(stack, row);
        }
    }

    /** The price factors of the last days as a small line, today's point marked. */
    private static void trend(GuiGraphics g, float[] history, int x, int y, int w, int h) {
        g.fill(x, y + h / 2, x + w, y + h / 2 + 1, 0x18FFFFFF);
        if (history.length < 2) {
            return;
        }
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float f : history) {
            min = Math.min(min, f);
            max = Math.max(max, f);
        }
        // keep "normal" (1.0) on the scale so small wiggles stay small
        min = Math.min(min, 0.9f);
        max = Math.max(max, 1.1f);
        int prevY = 0;
        for (int i = 0; i < history.length; i++) {
            int px = x + Math.round(i * (w - 1) / (float) (history.length - 1));
            int py = y + h - 1 - Math.round((history[i] - min) / (max - min) * (h - 1));
            if (i > 0) {
                int prevX = x + Math.round((i - 1) * (w - 1) / (float) (history.length - 1));
                int color = history[i] >= history[i - 1] ? 0xFF6BD08A : 0xFFE06B6B;
                for (int cx = prevX; cx <= px; cx++) {
                    float t = px == prevX ? 1 : (cx - prevX) / (float) (px - prevX);
                    int cy = Math.round(prevY + (py - prevY) * t);
                    g.fill(cx, cy, cx + 1, cy + 1, color);
                }
            }
            prevY = py;
        }
        g.fill(x + w - 2, prevY - 1, x + w + 1, prevY + 2, 0xFFFFFFFF);
    }

    private List<Component> marketTooltip(ItemStack stack, MarketSnapshot.Row row) {
        List<Component> lines = new ArrayList<>();
        lines.add(stack.getHoverName());
        lines.add(Component.translatable("data_center_addon.market.tip.price", GuiText.compactUsd(row.priceCents()))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("data_center_addon.market.tip.factor", GuiText.compactUsd(row.baseCents()),
                String.format(Locale.ROOT, "%.2f", row.factor()), percent(row.change())).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("data_center_addon.market.tip.demand", Math.round(row.demand() * 100))
                .withStyle(ChatFormatting.GRAY));
        if (row.history().length > 1) {
            float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
            for (float f : row.history()) {
                min = Math.min(min, f);
                max = Math.max(max, f);
            }
            lines.add(Component.translatable("data_center_addon.market.tip.range", row.history().length,
                    String.format(Locale.ROOT, "%.2f", min), String.format(Locale.ROOT, "%.2f", max)).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("data_center_addon.market.tip.note").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }
}
