package de.f4ked.data_center_addon.client.center;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.center.CenterPayloads;
import de.f4ked.data_center_addon.center.CenterView;
import de.f4ked.data_center_addon.client.ui.Scroll;
import de.f4ked.data_center_addon.client.ui.Ui;
import de.f4ked.data_center_addon.core.Money;
import de.f4ked.data_center_addon.economy.Bookkeeping;
import de.f4ked.data_center_addon.progression.GoalText;
import de.f4ked.data_center_addon.progression.Progress;
import de.f4ked.data_center_addon.progression.Rates;
import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.progression.Stage;
import de.f4ked.data_center_addon.progression.Unlocks;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The company, in three tabs: the expansion stages with the goals of the next one and what it unlocks; the
 * one research tree with a button per node; and the Ruf with what moves it.
 */
final class CompanyArea implements Area {
    private static final int RESEARCH_ROW = 26, RESEARCH_BUTTON = 74;

    private final Scroll researchScroll = new Scroll();
    private final Scroll rufScroll = new Scroll();
    private int tab;

    @Override
    public void render(Ui ui, CenterView view, int x, int y, int w, int h) {
        int top = ui.tabs(List.of(Component.translatable("data_center_addon.center.company.tab.stage"),
                Component.translatable("data_center_addon.center.company.tab.research"),
                Component.translatable("data_center_addon.center.company.tab.ruf")), tab, x, y, w, i -> tab = i);
        ui.panel(x, top, w, y + h - top);
        int tx = x + 6, tw = w - 12, ty = top + 6, bottom = y + h - 4;
        switch (tab) {
            case 1 -> research(ui, view, x, tx, ty, tw, bottom);
            case 2 -> ruf(ui, view, x, tx, ty, tw, bottom);
            default -> stage(ui, view, tx, ty, tw);
        }
    }

    // ------------------------------------------------------------------ stage

    private void stage(Ui ui, CenterView view, int x, int y, int w) {
        GuiGraphics g = ui.graphics();
        Stage[] stages = Stage.values();
        int gap = 3, bw = (w - (stages.length - 1) * gap) / stages.length;
        for (Stage stage : stages) {
            int bx = x + stage.ordinal() * (bw + gap);
            boolean done = stage.number() < view.stage(), current = stage.number() == view.stage();
            int border = done ? TechPanel.GOOD : current ? TechPanel.ACCENT : TechPanel.OUTLINE;
            g.fill(bx, y, bx + bw, y + 28, current ? 0x405AB0E0 : Ui.CONTENT_BG);
            g.fill(bx, y + 26, bx + bw, y + 28, border);
            ui.center(String.valueOf(stage.number()), bx + bw / 2, y + 4, done ? TechPanel.GOOD : current ? TechPanel.TEXT : Ui.LOCKED);
            String name = Component.translatable(stage.key()).getString();
            ui.text(name, bx + Math.max(2, (bw - ui.font.width(name)) / 2), y + 15, bw - 4,
                    current ? TechPanel.TEXT : done ? TechPanel.TEXT_MUTED : Ui.LOCKED);
            ui.tip(bx, y, bw, 28, unlockTip(stage));
        }
        y += 28 + 8;
        Stage stage = Stage.of(view.stage());
        if (stage.last()) {
            y = ui.heading(Component.translatable("data_center_addon.center.overview.goals_top"), x, y, w);
            ui.wrap(Component.translatable("data_center_addon.center.company.top"), x, y, w, TechPanel.GOOD);
            return;
        }
        Stage next = Stage.of(stage.number() + 1);
        int half = (w - 10) / 2;
        int gy = ui.heading(Component.translatable("data_center_addon.center.overview.goals", next.number(),
                Component.translatable(next.key())), x, y, half);
        for (Progress.GoalStatus goal : view.goals()) {
            gy = ui.progress(GoalText.text(goal.goal()), GoalText.value(goal.goal(), goal.value()),
                    goal.value() / Math.max(1e-9, goal.goal().target()), goal.met(), x, gy, half);
        }
        ui.wrap(Component.translatable("data_center_addon.center.company.goals_hint"), x, gy + 2, half, TechPanel.TEXT_MUTED);

        int ux = x + half + 10, uw = w - half - 10;
        int uy = ui.heading(Component.translatable("data_center_addon.center.company.unlocks", next.number()), ux, y, uw);
        for (Component line : unlocks(next)) {
            uy = ui.wrap(Component.literal("• ").append(line), ux, uy, uw, TechPanel.TEXT) + 2;
        }
    }

    /** What reaching {@code stage} brings. */
    private static List<Component> unlocks(Stage stage) {
        List<Component> lines = new ArrayList<>();
        for (Unlocks.Feature feature : Unlocks.Feature.values()) {
            if (feature.stage == stage.number()) {
                lines.add(Component.translatable(feature.key() + ".what"));
            }
        }
        long research = java.util.Arrays.stream(Research.values()).filter(r -> r.stage == stage.number()).count();
        if (research > 0) {
            lines.add(Component.translatable("data_center_addon.center.company.unlock_research", research));
        }
        lines.add(Component.translatable("data_center_addon.center.company.unlock_customers", stage.reputationCap / 10));
        lines.add(Component.translatable("data_center_addon.center.company.unlock_experience", Rates.STAGE_EXPERIENCE * stage.number()));
        if (stage.number() >= 2) {
            lines.add(Component.translatable("data_center_addon.center.company.unlock_costs").withColor(TechPanel.WARN));
        }
        return lines;
    }

    private static List<Component> unlockTip(Stage stage) {
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("data_center_addon.center.head.stage", stage.number(), Component.translatable(stage.key())));
        if (stage.number() > 1) {
            unlocks(stage).forEach(line -> tip.add(Component.literal("• ").append(line).withColor(TechPanel.TEXT_MUTED)));
        }
        return tip;
    }

    // ------------------------------------------------------------------ research

    private void research(Ui ui, CenterView view, int px, int x, int y, int w, int bottom) {
        long balance = view.ledger().current().balance();
        ui.text(Component.translatable("data_center_addon.center.research.head", view.experience()), x, y, TechPanel.VIOLET);
        ui.right(Component.translatable("data_center_addon.center.research.balance", Money.usd(balance)).getString(), x + w, y, TechPanel.TEXT_MUTED);
        int top = y + 13;
        int cy = researchScroll.begin(ui, px + 2, top, w + 8, bottom - top);
        int start = cy;
        for (Research.Branch branch : Research.Branch.values()) {
            List<Research> nodes = Research.of(branch);
            int from = nodes.stream().mapToInt(n -> n.stage).min().orElse(1);
            String note = view.stage() < from
                    ? Component.translatable("data_center_addon.center.nav.stage", from).getString() : "";
            cy = ui.heading(Component.translatable(branch.key()), note, x, cy, w - 4);
            int index = 0;
            for (Research node : nodes) {
                researchRow(ui, view, node, balance, x, cy, w - 4, index++);
                cy += RESEARCH_ROW;
            }
            cy += 4;
        }
        researchScroll.end(ui, cy - start);
    }

    private void researchRow(Ui ui, CenterView view, Research node, long balance, int x, int y, int w, int index) {
        ui.stripe(x, y - 1, w, RESEARCH_ROW, index);
        int level = view.level(node);
        boolean maxed = level >= node.max, stageOk = view.stage() >= node.stage;
        int nameColor = !stageOk ? Ui.LOCKED : maxed ? TechPanel.GOOD : TechPanel.TEXT;
        int textW = w - RESEARCH_BUTTON - 8;
        String levels = level + "/" + node.max;
        ui.text(Component.translatable(node.key()).getString(), x + 2, y + 2, textW - ui.font.width(levels) - 6, nameColor);
        ui.right(levels, x + textW, y + 2, maxed ? TechPanel.GOOD : TechPanel.TEXT_MUTED);
        int shown = Math.min(node.max, maxed ? level : level + 1);
        String effect = Component.translatable(node.key() + ".effect", number(node.effect(shown))).getString();
        String cost = maxed ? Component.translatable("data_center_addon.research.maxed").getString()
                : Component.translatable("data_center_addon.center.research.cost", node.experience(level + 1),
                Money.usd(view.cents(node))).getString();
        ui.text(effect, x + 2, y + 13, textW - ui.font.width(cost) - 8, TechPanel.TEXT_MUTED);
        ui.right(cost, x + textW, y + 13, maxed ? TechPanel.GOOD : Ui.PROFIT);
        ui.tip(x, y, textW, RESEARCH_ROW - 2, List.of(Component.translatable(node.key()),
                Component.translatable(node.key() + ".desc").withColor(TechPanel.TEXT_MUTED)));

        Component why = maxed ? Component.translatable("data_center_addon.research.maxed")
                : !stageOk ? Component.translatable("data_center_addon.research.needs_stage", node.stage)
                : view.experience() < node.experience(level + 1)
                ? Component.translatable("data_center_addon.center.research.need_experience", node.experience(level + 1) - view.experience())
                : balance < view.cents(node)
                ? Component.translatable("data_center_addon.center.research.need_money", Money.usd(view.cents(node) - balance))
                : null;
        Runnable buy = why == null ? () -> CenterClient.act(CenterPayloads.Action.RESEARCH, node.ordinal()) : null;
        ui.button(Component.translatable("data_center_addon.center.research.buy").getString(), x + w - RESEARCH_BUTTON,
                y + 5, RESEARCH_BUTTON, buy, why == null ? null : List.of(why));
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format(Locale.ROOT, "%.1f", value);
    }

    // ------------------------------------------------------------------ ruf

    private void ruf(Ui ui, CenterView view, int px, int x, int y, int w, int bottom) {
        double ruf = view.ruf();
        int color = ControlCenterScreen.rufColor(ruf);
        String value = String.format(Locale.ROOT, "%.1f / 100", ruf);
        ui.text(Component.translatable("data_center_addon.center.ruf.title"), x, y, TechPanel.TEXT);
        ui.right(value, x + w, y, color);
        ui.bar(x, y + 11, w, 6, ruf / 100, color);
        int top = y + 24;
        int cy = rufScroll.begin(ui, px + 2, top, w + 8, bottom - top);
        int start = cy;
        int tw = w - 6;
        Stage stage = Stage.of(view.stage());
        cy = ui.heading(Component.translatable("data_center_addon.center.ruf.what"), x, cy, tw);
        cy = ui.wrap(Component.translatable("data_center_addon.center.ruf.what.text"), x, cy, tw, TechPanel.TEXT) + 6;
        cy = ui.heading(Component.translatable("data_center_addon.center.ruf.up"), x, cy, tw);
        cy = ui.wrap(Component.translatable("data_center_addon.center.ruf.uptime",
                Math.round(Rates.WORTHLESS_UPTIME * 100)), x, cy, tw, TechPanel.TEXT) + 6;
        cy = ui.heading(Component.translatable("data_center_addon.center.ruf.down"), x, cy, tw);
        cy = ui.wrap(Component.literal("• ").append(Component.translatable("data_center_addon.center.ruf.down.crash",
                Math.round(Rates.RUF_CRASH))), x, cy, tw, TechPanel.TEXT);
        cy = ui.wrap(Component.literal("• ").append(Component.translatable("data_center_addon.center.ruf.down.unpaid",
                Math.round(Bookkeeping.UNPAID_RUF))), x, cy, tw, TechPanel.TEXT) + 6;
        cy = ui.heading(Component.translatable("data_center_addon.center.ruf.customers"), x, cy, tw);
        long points = Math.round(Math.min(ruf * 10, stage.reputationCap));
        cy = ui.wrap(Component.translatable("data_center_addon.center.ruf.customers.text", points,
                stage.reputationCap, stage.number()), x, cy, tw, TechPanel.TEXT) + 2;
        rufScroll.end(ui, cy - start);
    }

    @Override
    public boolean scrolled(double mouseX, double mouseY, double amount) {
        return switch (tab) {
            case 1 -> researchScroll.scrolled(mouseX, mouseY, amount);
            case 2 -> rufScroll.scrolled(mouseX, mouseY, amount);
            default -> false;
        };
    }
}
