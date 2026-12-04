package de.f4ked.data_center_addon.client.center;

import com.example.datacenter.client.screen.TechPanel;
import de.f4ked.data_center_addon.center.CenterView;
import de.f4ked.data_center_addon.client.ledger.LedgerPanel;
import de.f4ked.data_center_addon.client.ui.Ui;
import de.f4ked.data_center_addon.core.Money;
import de.f4ked.data_center_addon.core.Notice;
import de.f4ked.data_center_addon.economy.Statement;
import de.f4ked.data_center_addon.progression.GoalText;
import de.f4ked.data_center_addon.progression.Progress;
import de.f4ked.data_center_addon.progression.Stage;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

/**
 * The overview: the month so far in four figures, the goals of the next stage and the newest notices; on its
 * second tab the monthly statements of the last two years ({@link LedgerPanel}).
 */
final class OverviewArea implements Area {
    private static final int NOTICES_SHOWN = 5;

    private final Consumer<Nav> choose;
    private final LedgerPanel ledger = new LedgerPanel();
    private int tab;

    OverviewArea(Consumer<Nav> choose) {
        this.choose = choose;
    }

    @Override
    public void render(Ui ui, CenterView view, int x, int y, int w, int h) {
        int top = ui.tabs(List.of(Component.translatable("data_center_addon.center.overview.tab.now"),
                Component.translatable("data_center_addon.center.overview.tab.history")), tab, x, y, w, i -> tab = i);
        int bottom = y + h;
        if (tab == 1) {
            ledger.update(view.ledger());
            int footer = bottom - 11;
            ledger.render(ui, x, top, w, footer - top - 2);
            ui.text(Component.translatable("data_center_addon.ledger.next_costs", Money.usd(view.ledger().staff()),
                    Money.usd(view.ledger().space())), x + 2, footer + 1, TechPanel.TEXT_MUTED);
            return;
        }
        ui.panel(x, top, w, bottom - top);
        now(ui, view, x + 6, top + 6, w - 12, bottom - 4);
    }

    private void now(Ui ui, CenterView view, int x, int y, int w, int bottom) {
        Statement month = view.ledger().current();
        int gap = 4, fw = (w - 3 * gap) / 4;
        long debt = month.debt();
        Component balanceLabel = debt > 0
                ? Component.translatable("data_center_addon.center.overview.balance_debt", Money.usd(debt))
                : Component.translatable("data_center_addon.center.overview.balance");
        ui.figure(balanceLabel, Money.usd(month.balance()), x, y, fw, month.balance() >= 0 ? TechPanel.TEXT : TechPanel.DANGER);
        ui.figure(Component.translatable("data_center_addon.center.overview.income"), Money.usd(month.income()),
                x + fw + gap, y, fw, TechPanel.GOOD);
        ui.figure(Component.translatable("data_center_addon.center.overview.costs"), Money.usd(-month.costs()),
                x + 2 * (fw + gap), y, fw, TechPanel.DANGER);
        ui.figure(Component.translatable("data_center_addon.center.overview.result"), Money.usd(month.result()),
                x + 3 * (fw + gap), y, fw, month.result() >= 0 ? Ui.PROFIT : TechPanel.DANGER);
        ui.tip(x, y, w, 26, List.of(Component.translatable("data_center_addon.center.overview.month.tip")));
        y += 26 + 8;

        int half = (w - 10) / 2;
        int goalsEnd = goals(ui, view, x, y, half);
        int noticesEnd = notices(ui, view, x + half + 10, y, w - half - 10);
        y = Math.max(goalsEnd, noticesEnd) + 4;

        if (!view.hooks().isEmpty() && y + 20 < bottom) {
            ui.graphics().fill(x, y, x + w, y + 1, TechPanel.WARN);
            ui.wrap(Component.translatable("data_center_addon.center.overview.hooks", view.hooks().size()), x, y + 4, w, TechPanel.WARN);
            ui.tip(x, y, w, 24, view.hooks().stream().map(s -> (Component) Component.literal(s)).toList());
        }
        ui.text(Component.translatable("data_center_addon.ledger.next_costs", Money.usd(view.ledger().staff()),
                Money.usd(view.ledger().space())), x, bottom - 10, TechPanel.TEXT_MUTED);
    }

    /** The goals of the next stage with their bars; returns the y below. */
    private int goals(Ui ui, CenterView view, int x, int y, int w) {
        Stage stage = Stage.of(view.stage());
        if (stage.last()) {
            y = ui.heading(Component.translatable("data_center_addon.center.overview.goals_top"), x, y, w);
            return ui.wrap(Component.translatable("data_center_addon.center.company.top"), x, y, w, TechPanel.GOOD);
        }
        Stage next = Stage.of(stage.number() + 1);
        long met = view.goals().stream().filter(Progress.GoalStatus::met).count();
        y = ui.heading(Component.translatable("data_center_addon.center.overview.goals", next.number(),
                Component.translatable(next.key())), met + "/" + view.goals().size(), x, y, w);
        for (Progress.GoalStatus goal : view.goals()) {
            y = ui.progress(GoalText.text(goal.goal()), GoalText.value(goal.goal(), goal.value()),
                    goal.value() / Math.max(1e-9, goal.goal().target()), goal.met(), x, y, w);
        }
        ui.button(Component.translatable("data_center_addon.center.overview.to_company").getString(), x, y + 1,
                () -> choose.accept(Nav.COMPANY));
        return y + Ui.BUTTON_H + 2;
    }

    /** The newest notices, new ones marked; returns the y below. */
    private int notices(Ui ui, CenterView view, int x, int y, int w) {
        String count = view.unread() > 0
                ? Component.translatable("data_center_addon.center.notices.new", view.unread()).getString() : "";
        y = ui.heading(Component.translatable("data_center_addon.center.nav.notices"), count, x, y, w);
        List<Notice> notices = view.notices();
        if (notices.isEmpty()) {
            return ui.wrap(Component.translatable("data_center_addon.center.notices.none"), x, y, w, TechPanel.TEXT_MUTED);
        }
        for (int i = 0; i < Math.min(NOTICES_SHOWN, notices.size()); i++) {
            Notice notice = notices.get(i);
            boolean fresh = i < view.unread();
            if (fresh) {
                ui.graphics().fill(x, y, x + 2, y + 9, TechPanel.ACCENT);
            }
            String text = notice.text().getString();
            ui.text(text, x + 5, y + 1, w - 5, fresh ? TechPanel.TEXT : TechPanel.TEXT_MUTED);
            ui.tip(x, y, w, 11, List.of(Component.literal(NoticesArea.date(notice.day())).withColor(TechPanel.TEXT_MUTED),
                    notice.text()));
            y += 11;
        }
        ui.button(Component.translatable("data_center_addon.center.overview.to_notices").getString(), x, y + 3,
                () -> choose.accept(Nav.NOTICES));
        return y + 3 + Ui.BUTTON_H + 2;
    }

    @Override
    public boolean scrolled(double mouseX, double mouseY, double amount) {
        return tab == 1 && ledger.scrolled(mouseX, mouseY, amount);
    }
}
