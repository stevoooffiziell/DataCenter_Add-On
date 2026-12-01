package de.f4ked.data_center_addon.client.ai;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.client.screen.GuiText;
import com.example.datacenter.client.screen.TechPanel;
import com.example.datacenter.client.screen.TechPanelScreen;
import de.f4ked.data_center_addon.ai.AiJobKind;
import de.f4ked.data_center_addon.ai.AiManagerMenu;
import de.f4ked.data_center_addon.ai.AiModelSize;
import de.f4ked.data_center_addon.ai.AiPayloads;
import de.f4ked.data_center_addon.ai.AiPods;
import de.f4ked.data_center_addon.ai.AiService;
import de.f4ked.data_center_addon.ai.AiSnapshot;
import de.f4ked.data_center_addon.progression.Research;
import de.f4ked.data_center_addon.core.GamePace;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The AI Manager screen, in three tabs:
 * <ul>
 *   <li><b>Jobs</b>: the running jobs with their progress (cancel button) and the offers (accept button).</li>
 *   <li><b>Models</b>: the own models, in training or sold as an API, and the sizes a new one can have.</li>
 *   <li><b>Research</b>: the AI research, its levels, costs and the AI experience it needs.</li>
 * </ul>
 * Above them, the accelerator compute the account gets and its jobs and models want.
 */
public class AiManagerScreen extends TechPanelScreen<AiManagerMenu> {
    private static final int W = 420, H = 256, PAD = 10, ROW_H = 20, BUTTON_W = 62, TAB_H = 14;
    private static final int CONTENT_BG = 0x40000000, STRIPE = 0x18FFFFFF, BUTTON_BG = 0xFF26303A, ON_ACCENT = 0xFF101418;
    private static final String[] TABS = {"jobs", "models", "research"};

    private record Click(int x, int y, int w, int h, Runnable action) {
    }

    /** The tab last open, kept while the game runs. */
    private static int tab;

    private final List<Click> clicks = new ArrayList<>();
    private List<Component> tooltip;
    private int mouseX, mouseY;

    public AiManagerScreen(AiManagerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = W;
        this.imageHeight = H;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // drawn in renderBg, in screen coordinates
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (tooltip != null) {
            g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        clicks.clear();
        tooltip = null;
        int x = leftPos, y = topPos;
        TechPanel.background(g, x, y, W, H);
        g.drawString(font, title, x + PAD + 2, y + 10, TechPanel.TEXT, true);
        AiSnapshot s = AiManagerClient.snapshotFor(menu.managerPos());
        tabs(g, x + PAD, y + 24);
        int cx = x + PAD, cy = y + 24 + TAB_H, cw = W - 2 * PAD, ch = H - 24 - TAB_H - PAD;
        g.fill(cx, cy, cx + cw, cy + ch, CONTENT_BG);
        if (s == null) {
            g.drawCenteredString(font, Component.translatable("data_center_addon.hosting.loading"), cx + cw / 2, cy + ch / 2 - 4,
                    TechPanel.TEXT_MUTED);
            return;
        }
        String era = Component.translatable(AiJobKind.Era.values()[Math.min(s.era(), AiJobKind.Era.values().length - 1)].key()).getString();
        g.drawString(font, era, x + W - PAD - 2 - font.width(era), y + 10, TechPanel.VIOLET, false);

        int tx = cx + 8, tw = cw - 16, ty = cy + 6, bottom = cy + ch;
        ty = computeLine(g, s, tx, ty, tw) + 4;
        switch (tab) {
            case 1 -> modelsTab(g, s, tx, ty, tw, bottom);
            case 2 -> researchTab(g, s, tx, ty, tw, bottom);
            default -> jobsTab(g, s, tx, ty, tw, bottom);
        }
    }

    private void tabs(GuiGraphics g, int x, int y) {
        int tabW = 96;
        for (int i = 0; i < TABS.length; i++) {
            int tx = x + i * (tabW + 2);
            boolean active = i == tab;
            boolean hovered = !active && hover(tx, y, tabW, TAB_H);
            g.fill(tx, y, tx + tabW, y + TAB_H, active ? CONTENT_BG : hovered ? 0x30FFFFFF : BUTTON_BG);
            if (active) {
                g.fill(tx, y, tx + tabW, y + 1, TechPanel.ACCENT);
            }
            g.drawCenteredString(font, Component.translatable("data_center_addon.ai.tab." + TABS[i]), tx + tabW / 2, y + 3,
                    active ? TechPanel.ACCENT : TechPanel.TEXT);
            int index = i;
            clicks.add(new Click(tx, y, tabW, TAB_H, () -> tab = index));
        }
    }

    // ------------------------------------------------------------------ jobs

    private void jobsTab(GuiGraphics g, AiSnapshot s, int tx, int ty, int tw, int bottom) {
        heading(g, tx, ty, tw, Component.translatable("data_center_addon.ai.running", s.active().size(), s.maxActive()));
        ty += 12;
        if (s.active().isEmpty()) {
            g.drawString(font, Component.translatable("data_center_addon.ai.none_running"), tx, ty + 5, TechPanel.TEXT_MUTED, false);
            ty += ROW_H;
        }
        for (int i = 0; i < s.active().size(); i++) {
            activeRow(g, s.active().get(i), tx, ty, tw, i);
            ty += ROW_H;
        }
        ty += 6;
        heading(g, tx, ty, tw, Component.translatable("data_center_addon.ai.offers"));
        ty += 12;
        boolean full = s.active().size() >= s.maxActive();
        for (int i = 0; i < s.offers().size() && ty + ROW_H <= bottom; i++) {
            offerRow(g, s.offers().get(i), tx, ty, tw, i, full);
            ty += ROW_H;
        }
    }

    /** "Accelerator compute: 12 GFLOPS of 20 GFLOPS wanted" with a bar, or why there is none. */
    private int computeLine(GuiGraphics g, AiSnapshot s, int x, int y, int w) {
        if (!s.connected()) {
            g.drawString(font, Component.translatable("data_center_addon.ai.not_connected"), x, y, TechPanel.WARN, false);
            return y + 12;
        }
        Component line = Component.translatable("data_center_addon.ai.compute", flops(s.compute()), flops(s.demand()));
        g.drawString(font, line, x, y, TechPanel.TEXT, false);
        String card = Component.translatable("data_center_addon.ai.reference", flops(s.reference())).getString();
        g.drawString(font, card, x + w - font.width(card), y, TechPanel.TEXT_MUTED, false);
        float ratio = s.demand() <= 0 ? 0 : Math.min(1f, s.compute() / (float) s.demand());
        TechPanel.bar(g, x, y + 11, w, 5, ratio, ratio >= 0.999f ? TechPanel.GOOD : TechPanel.WARN);
        return y + 18;
    }

    private void heading(GuiGraphics g, int x, int y, int w, Component text) {
        g.drawString(font, text, x, y, TechPanel.ACCENT, false);
        g.fill(x, y + 10, x + w, y + 11, 0x605AB0E0);
    }

    private void stripe(GuiGraphics g, int x, int y, int w, int index) {
        if (index % 2 == 1) {
            g.fill(x - 2, y, x + w + 2, y + ROW_H, STRIPE);
        }
    }

    private void activeRow(GuiGraphics g, AiSnapshot.Job job, int x, int y, int w, int index) {
        stripe(g, x, y, w, index);
        AiJobKind kind = job.jobKind();
        int nameW = (int) (w * 0.34);
        g.drawString(font, GuiText.fit(font, Component.translatable(kind.key()).getString(), nameW - 4), x, y + 3, TechPanel.TEXT, false);
        g.drawString(font, type(kind), x, y + 11, TechPanel.TEXT_MUTED, false);
        int bx = x + nameW, bw = (int) (w * 0.28);
        TechPanel.bar(g, bx, y + 5, bw, 8, job.progress(), job.strikes() > 0 ? TechPanel.WARN : TechPanel.GOOD);
        String status = kind.training
                ? Component.translatable("data_center_addon.ai.days_left", job.daysLeft()).getString()
                : Component.translatable("data_center_addon.ai.days_served", job.daysDone(), job.days()).getString();
        int sx = bx + bw + 6;
        g.drawString(font, GuiText.fit(font, status, x + w - BUTTON_W - 6 - sx), sx, y + 6, TechPanel.TEXT_MUTED, false);
        button(g, x + w - BUTTON_W, y + 3, Component.translatable("data_center_addon.ai.cancel").getString(),
                () -> send(job.id(), AiService.Action.CANCEL));
        if (hover(x, y, w - BUTTON_W - 4, ROW_H)) {
            tooltip = details(job, false);
        }
    }

    private void offerRow(GuiGraphics g, AiSnapshot.Job job, int x, int y, int w, int index, boolean full) {
        stripe(g, x, y, w, index);
        AiJobKind kind = job.jobKind();
        int nameW = (int) (w * 0.34);
        g.drawString(font, GuiText.fit(font, Component.translatable(kind.key()).getString(), nameW - 4), x, y + 3, TechPanel.TEXT, false);
        g.drawString(font, type(kind), x, y + 11, TechPanel.TEXT_MUTED, false);
        int col = x + nameW;
        g.drawString(font, Component.translatable("data_center_addon.ai.cards", job.cards()), col, y + 6, TechPanel.TEXT, false);
        col += (int) (w * 0.13);
        String pay = kind.training ? GuiText.compactUsd(job.payCents())
                : Component.translatable("data_center_addon.ai.per_day", GuiText.compactUsd(job.payCents())).getString();
        g.drawString(font, pay, col, y + 6, TechPanel.GOOD, false);
        col += (int) (w * 0.17);
        String days = Component.translatable("data_center_addon.ai.days", job.days()).getString();
        g.drawString(font, GuiText.fit(font, days, x + w - BUTTON_W - 6 - col), col, y + 6, TechPanel.TEXT_MUTED, false);
        button(g, x + w - BUTTON_W, y + 3, Component.translatable("data_center_addon.ai.accept").getString(),
                full ? null : () -> send(job.id(), AiService.Action.ACCEPT));
        if (hover(x, y, w - BUTTON_W - 4, ROW_H)) {
            tooltip = details(job, true);
        }
    }

    private Component type(AiJobKind kind) {
        return Component.translatable(kind.training ? "data_center_addon.ai.training" : "data_center_addon.ai.inference");
    }

    private List<Component> details(AiSnapshot.Job job, boolean offer) {
        AiJobKind kind = job.jobKind();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(kind.key()).withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable(kind.training ? "data_center_addon.ai.tip.training" : "data_center_addon.ai.tip.inference")
                .withStyle(ChatFormatting.GRAY));
        if (kind.training) {
            lines.add(Component.translatable("data_center_addon.ai.tip.work", job.cards(), job.days()));
            lines.add(Component.translatable("data_center_addon.ai.tip.pay_end", GuiText.compactUsd(job.payCents()))
                    .withStyle(ChatFormatting.GREEN));
        } else {
            lines.add(Component.translatable("data_center_addon.ai.tip.rate", flops(job.need()), job.days()));
            lines.add(Component.translatable("data_center_addon.ai.tip.pay_day", GuiText.compactUsd(job.payCents()))
                    .withStyle(ChatFormatting.GREEN));
        }
        lines.add(Component.translatable("data_center_addon.ai.tip.penalty", GuiText.compactUsd(job.penaltyCents()))
                .withStyle(ChatFormatting.RED));
        if (offer) {
            lines.add(Component.translatable("data_center_addon.ai.tip.expires", job.daysLeft()).withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("data_center_addon.ai.tip.now", flops(job.compute())).withStyle(ChatFormatting.GRAY));
            if (!kind.training) {
                lines.add(Component.translatable("data_center_addon.ai.tip.strikes", job.strikes(), AiService.MAX_STRIKES)
                        .withStyle(job.strikes() > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            }
        }
        return lines;
    }

    // ------------------------------------------------------------------ models

    private void modelsTab(GuiGraphics g, AiSnapshot s, int tx, int ty, int tw, int bottom) {
        heading(g, tx, ty, tw, Component.translatable("data_center_addon.ai.models", s.models().size(), AiService.MAX_MODELS));
        String storage = Component.translatable("data_center_addon.ai.storage", gb(s.storageGb())).getString();
        g.drawString(font, storage, tx + tw - font.width(storage), ty, TechPanel.TEXT_MUTED, false);
        ty += 12;
        if (s.models().isEmpty()) {
            g.drawString(font, Component.translatable("data_center_addon.ai.no_models"), tx, ty + 5, TechPanel.TEXT_MUTED, false);
            ty += ROW_H;
        }
        for (int i = 0; i < s.models().size(); i++) {
            modelRow(g, s.models().get(i), tx, ty, tw, i);
            ty += ROW_H;
        }
        ty += 6;
        heading(g, tx, ty, tw, Component.translatable("data_center_addon.ai.new_model"));
        ty += 12;
        boolean busy = s.modelTraining() || s.models().size() >= AiService.MAX_MODELS;
        AiModelSize[] sizes = AiModelSize.values();
        for (int i = 0; i < sizes.length && ty + ROW_H <= bottom; i++) {
            sizeRow(g, s, sizes[i], tx, ty, tw, i, busy);
            ty += ROW_H;
        }
        if (ty + 10 <= bottom) {
            g.drawString(font, GuiText.fit(font, Component.translatable("data_center_addon.ai.models_hint").getString(), tw),
                    tx, ty + 4, TechPanel.TEXT_MUTED, false);
        }
    }

    private Component modelName(AiSnapshot.Model m) {
        return Component.translatable("data_center_addon.ai.model.name", Component.translatable(m.modelSize().key()),
                Component.translatable(m.modelEra().modelKey()), m.id());
    }

    private void modelRow(GuiGraphics g, AiSnapshot.Model m, int x, int y, int w, int index) {
        stripe(g, x, y, w, index);
        int nameW = (int) (w * 0.34);
        g.drawString(font, GuiText.fit(font, modelName(m).getString(), nameW - 4), x, y + 3, TechPanel.TEXT, false);
        g.drawString(font, Component.translatable(m.done() ? "data_center_addon.ai.model.api" : "data_center_addon.ai.model.training"),
                x, y + 11, TechPanel.TEXT_MUTED, false);
        int bx = x + nameW, bw = (int) (w * 0.22);
        String status;
        if (m.done()) {
            TechPanel.bar(g, bx, y + 5, bw, 8, m.value(), m.value() > 0.4f ? TechPanel.GOOD : TechPanel.WARN);
            status = Component.translatable("data_center_addon.ai.model.status_api", percent(m.quality()),
                    GuiText.compactUsd(m.payCents())).getString();
        } else {
            TechPanel.bar(g, bx, y + 5, bw, 8, m.progress(), m.data() >= 0.999f ? TechPanel.GOOD : TechPanel.WARN);
            status = Component.translatable("data_center_addon.ai.model.status_training", percent(m.progress()),
                    percent(m.data())).getString();
        }
        int sx = bx + bw + 6;
        g.drawString(font, GuiText.fit(font, status, x + w - BUTTON_W - 6 - sx), sx, y + 6, TechPanel.TEXT_MUTED, false);
        button(g, x + w - BUTTON_W, y + 3,
                Component.translatable(m.done() ? "data_center_addon.ai.model.retire" : "data_center_addon.ai.model.drop").getString(),
                () -> send(m.id(), AiService.Action.RETIRE));
        if (hover(x, y, w - BUTTON_W - 4, ROW_H)) {
            tooltip = modelDetails(m);
        }
    }

    private List<Component> modelDetails(AiSnapshot.Model m) {
        List<Component> lines = new ArrayList<>();
        lines.add(modelName(m).copy().withStyle(ChatFormatting.WHITE));
        if (m.done()) {
            lines.add(Component.translatable("data_center_addon.ai.model.tip.api").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.quality", percent(m.quality()), percent(m.data())));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.serve", flops(m.rate())));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.pay", GuiText.compactUsd(m.payCents()), percent(m.value()))
                    .withStyle(ChatFormatting.GREEN));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.earned", GuiText.compactUsd(m.earned()))
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.aging").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("data_center_addon.ai.model.tip.training").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.progress", percent(m.progress()), flops(m.rate())));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.data", gb(m.dataGb()), percent(m.data()), percent(m.dataAvg()))
                    .withStyle(m.data() >= 0.999f ? ChatFormatting.GREEN : ChatFormatting.GOLD));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.quality_now", percent(0.3f + 0.7f * m.dataAvg()))
                    .withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("data_center_addon.ai.tip.now", flops(m.compute())).withStyle(ChatFormatting.GRAY));
        return lines;
    }

    private void sizeRow(GuiGraphics g, AiSnapshot s, AiModelSize size, int x, int y, int w, int index, boolean busy) {
        stripe(g, x, y, w, index);
        boolean unlocked = s.research(Research.AI_MODEL_SIZE) >= size.research;
        int nameW = (int) (w * 0.34);
        g.drawString(font, GuiText.fit(font, Component.translatable(size.key() + ".title").getString(), nameW - 4), x, y + 3,
                unlocked ? TechPanel.TEXT : TechPanel.TEXT_MUTED, false);
        g.drawString(font, Component.translatable("data_center_addon.ai.model.size_line", size.cards,
                GamePace.days(AiService.MODEL_DAYS)), x, y + 11, TechPanel.TEXT_MUTED, false);
        long data = s.modelDataGb(size);
        boolean enoughData = s.storageGb() >= data;
        int col = x + nameW;
        String dataText = Component.translatable("data_center_addon.ai.model.data_need", gb(data)).getString();
        g.drawString(font, dataText, col, y + 6, enoughData ? TechPanel.GOOD : TechPanel.WARN, false);
        String label = !unlocked ? Component.translatable("data_center_addon.ai.model.locked").getString()
                : Component.translatable("data_center_addon.ai.model.train").getString();
        button(g, x + w - BUTTON_W, y + 3, label, !unlocked || busy ? null : () -> send(size.ordinal(), AiService.Action.TRAIN));
        if (hover(x, y, w - BUTTON_W - 4, ROW_H)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(size.key() + ".title").withStyle(ChatFormatting.WHITE));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.size", size.cards, size.cards / 2).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("data_center_addon.ai.model.tip.data_need", gb(data), gb(s.storageGb()))
                    .withStyle(enoughData ? ChatFormatting.GREEN : ChatFormatting.GOLD));
            if (!unlocked) {
                lines.add(Component.translatable("data_center_addon.ai.model.tip.locked", size.research).withStyle(ChatFormatting.RED));
            } else if (busy) {
                lines.add(Component.translatable("data_center_addon.ai.model.tip.busy", AiService.MAX_MODELS).withStyle(ChatFormatting.GOLD));
            }
            tooltip = lines;
        }
    }

    // ------------------------------------------------------------------ research

    private void researchTab(GuiGraphics g, AiSnapshot s, int tx, int ty, int tw, int bottom) {
        heading(g, tx, ty, tw, Component.translatable("data_center_addon.ai.research"));
        String xp = Component.translatable("data_center_addon.ai.experience", s.experience()).getString();
        g.drawString(font, xp, tx + tw - font.width(xp), ty, TechPanel.VIOLET, false);
        ty += 12;
        List<Research> all = Research.of(Research.Branch.AI);
        for (int i = 0; i < all.size() && ty + ROW_H <= bottom; i++) {
            researchRow(g, s, all.get(i), tx, ty, tw, i);
            ty += ROW_H;
        }
        ty += 4;
        if (ty + 10 <= bottom) {
            g.drawString(font, GuiText.fit(font, Component.translatable("data_center_addon.ai.pods_hint",
                    Math.round(AiPods.BONUS * 100)).getString(), tw), tx, ty, TechPanel.TEXT_MUTED, false);
        }
    }

    private void researchRow(GuiGraphics g, AiSnapshot s, Research r, int x, int y, int w, int index) {
        stripe(g, x, y, w, index);
        int level = s.research(r);
        boolean max = level >= r.max;
        int nameW = (int) (w * 0.30);
        g.drawString(font, GuiText.fit(font, Component.translatable(r.key()).getString(), nameW - 4), x, y + 3, TechPanel.TEXT, false);
        g.drawString(font, Component.translatable("data_center_addon.ai.research.level", level, r.max), x, y + 11,
                TechPanel.TEXT_MUTED, false);
        int col = x + nameW;
        String effect = Component.translatable(r.key() + ".effect", number(r.effect(Math.max(1, level + (max ? 0 : 1))))).getString();
        int effectW = (int) (w * 0.38);
        g.drawString(font, GuiText.fit(font, effect, effectW - 4), col, y + 6, TechPanel.TEXT, false);
        col += effectW;
        Runnable action = null;
        String label;
        if (max) {
            label = Component.translatable("data_center_addon.ai.research.max").getString();
        } else {
            long need = r.experience(level + 1);
            boolean ready = s.experience() >= need;
            String req = ready ? GuiText.compactUsd(s.researchCents(r))
                    : Component.translatable("data_center_addon.ai.research.needs", need).getString();
            g.drawString(font, GuiText.fit(font, req, x + w - BUTTON_W - 6 - col), col, y + 6,
                    ready ? TechPanel.GOOD : TechPanel.WARN, false);
            label = Component.translatable("data_center_addon.ai.research.do").getString();
            if (ready) {
                action = () -> send(r.ordinal(), AiService.Action.RESEARCH);
            }
        }
        button(g, x + w - BUTTON_W, y + 3, label, action);
        if (hover(x, y, w - BUTTON_W - 4, ROW_H)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(r.key()).withStyle(ChatFormatting.WHITE));
            lines.add(Component.translatable(r.key() + ".desc").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("data_center_addon.ai.research.now", number(r.effect(level))));
            if (!max) {
                lines.add(Component.translatable("data_center_addon.ai.research.next", GuiText.compactUsd(s.researchCents(r)),
                        r.experience(level + 1)).withStyle(s.experience() >= r.experience(level + 1) ? ChatFormatting.GREEN : ChatFormatting.GOLD));
            }
            tooltip = lines;
        }
    }

    // ------------------------------------------------------------------ helpers

    private void button(GuiGraphics g, int x, int y, String label, Runnable action) {
        int h = 14;
        boolean hovered = action != null && hover(x, y, BUTTON_W, h);
        g.fill(x, y, x + BUTTON_W, y + h, hovered ? TechPanel.ACCENT : BUTTON_BG);
        g.drawCenteredString(font, GuiText.fit(font, label, BUTTON_W - 4), x + BUTTON_W / 2, y + 3,
                hovered ? ON_ACCENT : action == null ? TechPanel.TEXT_MUTED : TechPanel.TEXT);
        if (action != null) {
            clicks.add(new Click(x, y, BUTTON_W, h, action));
        }
    }

    private boolean hover(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private void send(int arg, AiService.Action action) {
        PacketDistributor.sendToServer(new AiPayloads.Change(menu.managerPos(), arg, action));
    }

    private static String percent(float share) {
        return Math.round(share * 100) + " %";
    }

    private static String number(double v) {
        return v == Math.rint(v) ? Long.toString(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    /** Storage in GB as GB, TB or PB. */
    static String gb(long gb) {
        if (gb >= 1_000_000) {
            return String.format(Locale.ROOT, "%.1f PB", gb / 1_000_000.0);
        }
        if (gb >= 1_000) {
            return String.format(Locale.ROOT, "%.1f TB", gb / 1_000.0);
        }
        return gb + " GB";
    }

    /** Compute per tick (or compute ticks) as FLOPS with an SI prefix. */
    static String flops(long compute) {
        double v = DataCenterApi.toFlops(compute);
        String[] units = {"", "k", "M", "G", "T", "P", "E", "Z"};
        int u = 0;
        while (v >= 1000 && u < units.length - 1) {
            v /= 1000;
            u++;
        }
        return String.format(Locale.ROOT, v >= 100 ? "%.0f %sFLOPS" : "%.1f %sFLOPS", v, units[u]);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Click c : clicks) {
                if (mouseX >= c.x && mouseX < c.x + c.w && mouseY >= c.y && mouseY < c.y + c.h) {
                    c.action.run();
                    if (minecraft != null) {
                        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
