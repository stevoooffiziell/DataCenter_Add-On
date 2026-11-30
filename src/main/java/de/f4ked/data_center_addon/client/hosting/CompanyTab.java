package de.f4ked.data_center_addon.client.hosting;

import com.example.datacenter.client.screen.GuiText;
import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.hosting.HostingManagerPayloads;
import de.f4ked.data_center_addon.hosting.HostingSnapshot;
import de.f4ked.data_center_addon.hosting.company.CompanyService;
import de.f4ked.data_center_addon.hosting.company.CompanySnapshot;
import de.f4ked.data_center_addon.hosting.company.Research;
import de.f4ked.data_center_addon.hosting.contract.ContractRarity;
import de.f4ked.data_center_addon.hosting.contract.ContractService;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import static de.f4ked.data_center_addon.client.hosting.Panel.LINE_H;
import static de.f4ked.data_center_addon.client.hosting.Panel.ROW_H;
import static de.f4ked.data_center_addon.client.hosting.Panel.TEXT_DY;

/**
 * Company: level and the month's goals, research, the large customer project and the founding phase, each
 * its own view behind a switch at the top. With company progression off only the founding phase is shown.
 */
final class CompanyTab implements ManagerTab {
    private static final int SWITCH_H = 18;
    private static final int BUTTON_W = 70;

    private enum View { GOALS, RESEARCH, PROJECT, STARTUP }

    private final Panel panel;
    private final Supplier<BlockPos> manager;
    private final StartupTab startup;
    private final Confirm abandon = new Confirm();
    private View view = View.GOALS;

    CompanyTab(Panel panel, Supplier<BlockPos> manager) {
        this.panel = panel;
        this.manager = manager;
        this.startup = new StartupTab(panel, manager);
    }

    @Override
    public void render(GuiGraphics g, HostingSnapshot s, int x, int y, int w, int h) {
        CompanySnapshot c = s.company();
        if (!c.enabled()) {
            startup.render(g, s, x, y, w, h);
            return;
        }
        View[] views = c.projects() ? View.values() : new View[]{View.GOALS, View.RESEARCH, View.STARTUP};
        int sw = (w - (views.length - 1) * 4) / views.length;
        for (int i = 0; i < views.length; i++) {
            View v = views[i];
            String label = company("view." + v.name().toLowerCase(Locale.ROOT));
            if (v == View.RESEARCH && c.points() > 0) {
                label += " (" + c.points() + ")";
            } else if (v == View.PROJECT && c.offer().exists() && !c.active().exists()) {
                label += " ●";
            }
            panel.toggle(g, x + i * (sw + 4), y, sw, label, view == v, () -> view = v);
        }
        if (!c.projects() && view == View.PROJECT) {
            view = View.GOALS;
        }
        int cy = y + SWITCH_H, ch = h - SWITCH_H;
        switch (view) {
            case GOALS -> goals(g, c, x, cy, w);
            case RESEARCH -> research(g, c, x, cy, w);
            case PROJECT -> project(g, s, c, x, cy, w, ch);
            case STARTUP -> startup.render(g, s, x, cy, w, ch);
        }
    }

    // ------------------------------------------------------------------ level and goals

    private void goals(GuiGraphics g, CompanySnapshot c, int x, int y, int w) {
        // level, experience bar, research points
        String level = Component.translatable("data_center_addon.company.level", c.level()).getString();
        g.drawString(panel.font, level, x, y, TechPanel.TEXT, false);
        String points = Component.translatable("data_center_addon.company.points", c.points()).getString();
        int pw = panel.font.width(points);
        g.drawString(panel.font, points, x + w - pw, y, c.points() > 0 ? TechPanel.ACCENT : TechPanel.TEXT_MUTED, false);
        int ty = y + LINE_H + 1;
        String xp = c.xpNext() > 0
                ? GuiText.compactNumber(c.xp()) + " / " + GuiText.compactNumber(c.xpNext()) + " " + company("xp")
                : company("max_level");
        int xpW = panel.font.width(xp) + 6;
        TechPanel.bar(g, x, ty, w - xpW, 9, c.xpNext() > 0 ? (float) c.xp() / c.xpNext() : 1f, TechPanel.ACCENT);
        g.drawString(panel.font, xp, x + w - xpW + 6, ty + 1, TechPanel.TEXT_MUTED, false);
        if (panel.hover(x, y, w, LINE_H + 10)) {
            panel.tooltip(List.of(Component.translatable("data_center_addon.company.level.tip").withStyle(ChatFormatting.AQUA),
                    Component.translatable("data_center_addon.company.level.sources").withStyle(ChatFormatting.GRAY),
                    Component.translatable("data_center_addon.company.points.tip").withStyle(ChatFormatting.GRAY)));
        }
        ty += 13;
        if (c.projects() && c.level() < CompanyService.PROJECT_LEVEL) {
            panel.line(g, Component.translatable("data_center_addon.company.projects_at", CompanyService.PROJECT_LEVEL).getString(),
                    x, ty, w, TechPanel.TEXT_MUTED);
            ty += LINE_H;
        }
        ty += 4;

        // the month's goals
        panel.sectionTitle(g, x, ty, w, Component.translatable("data_center_addon.company.goals", c.goalDaysLeft()).getString());
        ty += 14;
        int rewardW = 90;
        for (int i = 0; i < c.goals().size(); i++) {
            CompanySnapshot.Goal goal = c.goals().get(i);
            Panel.stripe(g, x, ty, w, i);
            g.drawString(panel.font, goal.done() ? "✔" : "○", x, ty + TEXT_DY, goal.done() ? TechPanel.GOOD : TechPanel.TEXT_MUTED, false);
            int textW = (int) ((w - rewardW) * 0.55);
            panel.line(g, goalText(goal).getString(), x + 10, ty + TEXT_DY, textW - 12, goal.done() ? TechPanel.TEXT_MUTED : TechPanel.TEXT);
            int barX = x + textW;
            int barW = w - rewardW - textW - 6;
            float ratio = goal.target() <= 0 ? 1 : (float) Math.min(1.0, (double) goal.progress() / goal.target());
            TechPanel.bar(g, barX, ty + 3, Math.max(20, barW - 54), 9, ratio, goal.done() ? TechPanel.GOOD : TechPanel.ACCENT);
            panel.line(g, goalProgress(goal), barX + Math.max(20, barW - 54) + 4, ty + TEXT_DY, 52, TechPanel.TEXT_MUTED);
            String reward = GuiText.compactUsd(goal.rewardCents()) + " · " + goal.rewardXp() + " " + company("xp");
            int rw = panel.font.width(reward);
            g.drawString(panel.font, reward, x + w - rw, ty + TEXT_DY, goal.done() ? TechPanel.TEXT_MUTED : TechPanel.GOOD, false);
            ty += ROW_H;
        }
        if (c.goals().isEmpty()) {
            panel.line(g, company("goals.none"), x, ty + TEXT_DY, w, TechPanel.TEXT_MUTED);
            ty += ROW_H;
        }
        ty += 3;
        panel.line(g, (c.setBonus() ? "✔ " : "○ ") + company("goals.bonus"), x, ty, w, c.setBonus() ? TechPanel.GOOD : TechPanel.TEXT_MUTED);
        ty += LINE_H + 6;

        // what the research does now, in short
        List<String> active = new ArrayList<>();
        for (Research r : Research.values()) {
            int lvl = c.research(r);
            if (lvl > 0) {
                active.add(effectText(r, lvl));
            }
        }
        panel.sectionTitle(g, x, ty, w, company("active_research"));
        ty += 14;
        panel.wrapped(g, Component.literal(active.isEmpty() ? company("active_research.none") : String.join(" · ", active)),
                x, ty, w, active.isEmpty() ? TechPanel.TEXT_MUTED : TechPanel.TEXT, 3);
    }

    private static Component goalText(CompanySnapshot.Goal goal) {
        CompanyService.GoalKind kind = CompanyService.GoalKind.values()[Math.min(goal.kind(), CompanyService.GoalKind.values().length - 1)];
        return switch (kind) {
            case REVENUE -> Component.translatable(kind.key(), GuiText.compactUsd(goal.target()));
            case RARE_CONTRACT -> Component.translatable(kind.key(), Component.translatable(ContractRarity.of(goal.param()).translationKey())
                    .withColor(ContractService.color(ContractRarity.of(goal.param()))));
            case RUF -> Component.translatable(kind.key(), String.format(Locale.ROOT, "%.1f %%", goal.target() / 10.0));
            default -> Component.translatable(kind.key(), GuiText.compactNumber(goal.target()));
        };
    }

    private static String goalProgress(CompanySnapshot.Goal goal) {
        CompanyService.GoalKind kind = CompanyService.GoalKind.values()[Math.min(goal.kind(), CompanyService.GoalKind.values().length - 1)];
        return switch (kind) {
            case REVENUE -> GuiText.compactUsd(goal.progress());
            case RUF -> String.format(Locale.ROOT, "%.1f %%", goal.progress() / 10.0);
            default -> GuiText.compactNumber(goal.progress()) + "/" + GuiText.compactNumber(goal.target());
        };
    }

    // ------------------------------------------------------------------ research

    private void research(GuiGraphics g, CompanySnapshot c, int x, int y, int w) {
        int tableW = w - BUTTON_W - 6;
        int[] col = Panel.columns(x, tableW, 0, 0.40, 0.55, 0.76);
        panel.line(g, Component.translatable("data_center_addon.company.research.header", c.points(), c.level()).getString(),
                x, y + TEXT_DY, w, c.points() > 0 ? TechPanel.ACCENT : TechPanel.TEXT_MUTED);
        g.fill(x, y + ROW_H, x + w, y + ROW_H + 1, Panel.HEADER_LINE);
        int ty = y + ROW_H + 2;
        Research[] all = Research.values();
        for (int i = 0; i < all.length; i++) {
            Research r = all[i];
            int lvl = c.research(r);
            boolean max = lvl >= r.max;
            int next = lvl + 1;
            boolean levelOk = max || c.level() >= r.minCompanyLevel(next);
            boolean pointsOk = max || c.points() >= Research.points(next);
            boolean hovered = panel.hover(x, ty, tableW, ROW_H);
            if (hovered) {
                g.fill(x - 4, ty, x + tableW + 4, ty + ROW_H, Panel.ROW_HOVER);
                panel.tooltip(researchTooltip(c, r));
            } else {
                Panel.stripe(g, x, ty, tableW, i);
            }
            panel.cell(g, Component.translatable(r.key()).getString(), col, 0, ty, lvl > 0 ? TechPanel.TEXT : TechPanel.TEXT_MUTED);
            panel.cell(g, pips(lvl, r.max), col, 1, ty, lvl > 0 ? TechPanel.ACCENT : TechPanel.TEXT_MUTED);
            panel.cell(g, lvl > 0 ? effectValue(r, lvl) : "–", col, 2, ty, lvl > 0 ? TechPanel.GOOD : TechPanel.TEXT_MUTED);
            String cost = max ? "" : Research.points(next) + " " + company("points_short")
                    + (c.researchCost(r) > 0 ? " · " + GuiText.compactUsd(c.researchCost(r)) : "");
            panel.cell(g, cost, col, 3, ty, pointsOk ? TechPanel.TEXT_MUTED : TechPanel.WARN);
            int bx = x + w - BUTTON_W;
            if (max) {
                panel.button(g, bx, ty + 1, BUTTON_W, company("research.max"), Panel.BUTTON_OFF, null);
            } else if (!levelOk) {
                panel.button(g, bx, ty + 1, BUTTON_W, Component.translatable("data_center_addon.company.research.needs_level",
                        r.minCompanyLevel(next)).getString(), Panel.BUTTON_OFF, null);
            } else if (!pointsOk) {
                panel.button(g, bx, ty + 1, BUTTON_W, company("research.do"), Panel.BUTTON_OFF, null);
            } else {
                panel.button(g, bx, ty + 1, BUTTON_W, company("research.do"), Panel.BUTTON_PRIMARY,
                        () -> send(CompanyService.Action.RESEARCH, r.ordinal()));
            }
            ty += ROW_H;
        }
    }

    private static List<Component> researchTooltip(CompanySnapshot c, Research r) {
        int lvl = c.research(r);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(r.key()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable(r.key() + ".desc").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("data_center_addon.company.research.now",
                lvl > 0 ? effectValue(r, lvl) : "–", lvl, r.max).withStyle(ChatFormatting.GRAY));
        if (lvl < r.max) {
            int next = lvl + 1;
            lines.add(Component.translatable("data_center_addon.company.research.next", effectValue(r, next)).withStyle(ChatFormatting.GREEN));
            lines.add(Component.translatable("data_center_addon.company.research.cost", Research.points(next),
                    GuiText.compactUsd(c.researchCost(r))).withStyle(c.points() >= Research.points(next) ? ChatFormatting.GRAY : ChatFormatting.GOLD));
            if (c.level() < r.minCompanyLevel(next)) {
                lines.add(Component.translatable("data_center_addon.company.research.level_tip", r.minCompanyLevel(next))
                        .withStyle(ChatFormatting.GOLD));
            }
        }
        return lines;
    }

    /** "+12 %", "+2", "+3 classes" */
    private static String effectValue(Research r, int level) {
        double e = r.effect(level);
        return switch (r) {
            case CONTRACT_SLOTS, OFFER_SLOTS -> "+" + (int) e;
            case SCOUTING -> Component.translatable("data_center_addon.company.research.classes",
                    String.format(Locale.ROOT, "%.1f", e)).getString();
            case RISK -> "−" + Math.round(e) + " %";
            case PROJECT_MANAGEMENT -> "+" + Math.round(e) + " % · +" + 2 * level + " " + Texts.contract("days_short");
            default -> "+" + Math.round(e) + " %";
        };
    }

    /** "Negotiation +12 %" */
    private static String effectText(Research r, int level) {
        return Component.translatable(r.key()).getString() + " " + effectValue(r, level);
    }

    /** ■■□ */
    private static String pips(int level, int max) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < max; i++) {
            sb.append(i < level ? '■' : '□');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ project

    private void project(GuiGraphics g, HostingSnapshot s, CompanySnapshot c, int x, int y, int w, int h) {
        CompanySnapshot.Project p = c.active().exists() ? c.active() : c.offer();
        if (!p.exists()) {
            Component message;
            if (c.level() < CompanyService.PROJECT_LEVEL) {
                message = Component.translatable("data_center_addon.company.project.locked", CompanyService.PROJECT_LEVEL);
            } else if (c.nextOfferDays() > 0) {
                message = Component.translatable("data_center_addon.company.project.wait", c.nextOfferDays(), c.projectsDone());
            } else {
                message = Component.translatable("data_center_addon.company.project.soon", c.projectsDone());
            }
            panel.message(g, x, y, w, h, message);
            return;
        }
        boolean running = c.active().exists();
        ContractRarity rarity = ContractRarity.of(p.rarity());
        int color = 0xFF000000 | ContractService.color(rarity);

        // title: name, client, rarity
        String rarityName = Component.translatable(rarity.translationKey()).getString();
        int rw = panel.font.width(rarityName);
        g.fill(x - 4, y, x - 2, y + LINE_H * 2, color);
        panel.line(g, Component.translatable("data_center_addon.company.project.kind." + p.kind()).getString(), x, y, w - rw - 8, color);
        g.drawString(panel.font, rarityName, x + w - rw, y, color, false);
        int ty = y + LINE_H;
        String sub = running
                ? Component.translatable("data_center_addon.company.project.client_running", ContractService.clientName(p.client()),
                p.current() + 1, p.stages().size()).getString()
                : Component.translatable("data_center_addon.company.project.client_offer", ContractService.clientName(p.client()),
                p.expiresIn()).getString();
        panel.line(g, sub, x, ty, w, TechPanel.TEXT_MUTED);
        ty += LINE_H + 4;

        // stages
        panel.sectionTitle(g, x, ty, w, company("project.stages"));
        ty += 14;
        int payW = 50;
        for (int i = 0; i < p.stages().size(); i++) {
            CompanySnapshot.Stage st = p.stages().get(i);
            boolean done = running && i < p.current();
            boolean current = running && i == p.current();
            if (current) {
                g.fill(x - 4, ty, x + w + 4, ty + ROW_H, Panel.ROW_SELECTED);
            } else {
                Panel.stripe(g, x, ty, w, i);
            }
            String mark = done ? "✔" : current ? "▶" : "○";
            g.drawString(panel.font, mark, x, ty + TEXT_DY, done ? TechPanel.GOOD : current ? TechPanel.ACCENT : TechPanel.TEXT_MUTED, false);
            int textW = current ? (int) ((w - payW) * 0.55) : w - payW - 70;
            panel.line(g, stageText(st, current || done).getString(), x + 10, ty + TEXT_DY, textW - 12,
                    done ? TechPanel.TEXT_MUTED : TechPanel.TEXT);
            if (current) {
                int barX = x + textW;
                int barW = w - payW - textW - 60;
                long goal = st.kind() == CompanyService.StageKind.RESERVE.ordinal() ? st.need() : st.target();
                float ratio = goal <= 0 ? 0 : (float) Math.min(1.0, (double) st.progress() / goal);
                TechPanel.bar(g, barX, ty + 3, Math.max(20, barW), 9, ratio, TechPanel.ACCENT);
                int left = Math.max(0, st.deadline() - st.daysUsed());
                panel.line(g, Component.translatable("data_center_addon.company.project.days_left", left).getString(),
                        barX + Math.max(20, barW) + 4, ty + TEXT_DY, 56, left <= 2 ? TechPanel.WARN : TechPanel.TEXT_MUTED);
                if (panel.hover(x, ty, w, ROW_H)) {
                    panel.tooltip(stageTooltip(st));
                }
            } else if (!done) {
                panel.line(g, Component.translatable("data_center_addon.company.project.deadline", st.deadline()).getString(),
                        x + w - payW - 66, ty + TEXT_DY, 62, TechPanel.TEXT_MUTED);
            }
            String pay = GuiText.compactUsd(st.payCents());
            int pw = panel.font.width(pay);
            g.drawString(panel.font, pay, x + w - pw, ty + TEXT_DY, done ? TechPanel.TEXT_MUTED : TechPanel.GOOD, false);
            ty += ROW_H;
        }

        // reward at the end, and the button
        ty += 4;
        String reward = Component.translatable("data_center_addon.company.project.reward", GuiText.compactUsd(p.finalCents()),
                p.renown(), p.xp(), p.points()).getString();
        panel.line(g, reward, x, ty + TEXT_DY, w - BUTTON_W - 8, TechPanel.GOOD);
        if (panel.hover(x, ty, w - BUTTON_W - 8, ROW_H)) {
            panel.tooltip(List.of(Component.translatable("data_center_addon.company.project.reward.tip",
                            GuiText.compactUsd(p.stagePayCents() + p.finalCents())).withStyle(ChatFormatting.GRAY),
                    Component.translatable("data_center_addon.company.project.fail_tip", p.renown() / 2).withStyle(ChatFormatting.GOLD)));
        }
        int bx = x + w - BUTTON_W;
        if (running) {
            boolean confirming = abandon.armed(p.id());
            panel.button(g, bx, ty, BUTTON_W, company(confirming ? "project.confirm" : "project.abandon"),
                    confirming ? TechPanel.DANGER : TechPanel.SLOT_BG,
                    () -> abandon.click(p.id(), () -> send(CompanyService.Action.ABANDON_PROJECT, p.id())));
        } else {
            panel.button(g, bx, ty, BUTTON_W, company("project.accept"), Panel.BUTTON_PRIMARY,
                    () -> send(CompanyService.Action.ACCEPT_PROJECT, p.id()));
        }
        ty += ROW_H + 2;
        if (!running) {
            panel.wrapped(g, Component.translatable("data_center_addon.company.project.note"), x, ty, w, TechPanel.TEXT_MUTED, 2);
        }
    }

    /** What a stage asks for; before it starts only the kind (its target is set when it starts). */
    private static Component stageText(CompanySnapshot.Stage st, boolean started) {
        CompanyService.StageKind kind = CompanyService.StageKind.values()[Math.min(st.kind(), CompanyService.StageKind.values().length - 1)];
        if (!started || st.target() <= 0) {
            return kind == CompanyService.StageKind.RESERVE
                    ? Component.translatable(kind.key() + ".preview", st.need())
                    : Component.translatable(kind.key() + ".preview");
        }
        return switch (kind) {
            case RESERVE -> Component.translatable(kind.key(), st.target(), Texts.productName(st.product()), st.progress(), st.need());
            case REVENUE -> Component.translatable(kind.key(), GuiText.compactUsd(st.progress()), GuiText.compactUsd(st.target()));
            default -> Component.translatable(kind.key(), GuiText.compactNumber(st.progress()), GuiText.compactNumber(st.target()));
        };
    }

    private static List<Component> stageTooltip(CompanySnapshot.Stage st) {
        CompanyService.StageKind kind = CompanyService.StageKind.values()[Math.min(st.kind(), CompanyService.StageKind.values().length - 1)];
        List<Component> lines = new ArrayList<>();
        lines.add(stageText(st, true).copy().withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable(kind.key() + ".tip").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("data_center_addon.company.project.stage_days", st.daysUsed(), st.deadline())
                .withStyle(ChatFormatting.GRAY));
        return lines;
    }

    // ------------------------------------------------------------------ helpers

    /** {@code data_center_addon.company.<key>} */
    private static String company(String key) {
        return Component.translatable("data_center_addon.company." + key).getString();
    }

    private void send(CompanyService.Action action, int arg) {
        Panel.send(new HostingManagerPayloads.CompanyChange(manager.get(), action, arg));
    }
}
