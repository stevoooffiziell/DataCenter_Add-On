package de.f4ked.data_center_addon.client.ai;

import com.example.datacenter.api.DataCenterApi;
import com.example.datacenter.client.screen.GuiText;
import com.example.datacenter.client.screen.TechPanel;
import com.example.datacenter.client.screen.TechPanelScreen;
import de.f4ked.data_center_addon.ai.AiJobKind;
import de.f4ked.data_center_addon.ai.AiManagerMenu;
import de.f4ked.data_center_addon.ai.AiPayloads;
import de.f4ked.data_center_addon.ai.AiService;
import de.f4ked.data_center_addon.ai.AiSnapshot;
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
 * The AI Manager screen: the accelerator compute the account gets and its jobs want, the running jobs with
 * their progress (cancel button) and the offers (accept button).
 */
public class AiManagerScreen extends TechPanelScreen<AiManagerMenu> {
    private static final int W = 420, H = 236, PAD = 10, ROW_H = 20, BUTTON_W = 62;
    private static final int CONTENT_BG = 0x40000000, STRIPE = 0x18FFFFFF, BUTTON_BG = 0xFF26303A, ON_ACCENT = 0xFF101418;

    private record Click(int x, int y, int w, int h, Runnable action) {
    }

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
        int cx = x + PAD, cy = y + 26, cw = W - 2 * PAD, ch = H - 26 - PAD;
        g.fill(cx, cy, cx + cw, cy + ch, CONTENT_BG);
        if (s == null) {
            g.drawCenteredString(font, Component.translatable("data_center_addon.hosting.loading"), cx + cw / 2, cy + ch / 2 - 4,
                    TechPanel.TEXT_MUTED);
            return;
        }
        String era = Component.translatable(AiJobKind.Era.values()[Math.min(s.era(), AiJobKind.Era.values().length - 1)].key()).getString();
        g.drawString(font, era, x + W - PAD - 2 - font.width(era), y + 10, TechPanel.VIOLET, false);

        int tx = cx + 8, tw = cw - 16, ty = cy + 6;
        ty = computeLine(g, s, tx, ty, tw);
        ty += 4;
        heading(g, tx, ty, tw, Component.translatable("data_center_addon.ai.running", s.active().size(), AiService.MAX_ACTIVE));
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
        boolean full = s.active().size() >= AiService.MAX_ACTIVE;
        for (int i = 0; i < s.offers().size() && ty + ROW_H <= cy + ch; i++) {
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

    private void activeRow(GuiGraphics g, AiSnapshot.Job job, int x, int y, int w, int index) {
        if (index % 2 == 1) {
            g.fill(x - 2, y, x + w + 2, y + ROW_H, STRIPE);
        }
        AiJobKind kind = job.jobKind();
        int nameW = (int) (w * 0.34);
        g.drawString(font, GuiText.fit(font, Component.translatable(kind.key()).getString(), nameW - 4), x, y + 3, TechPanel.TEXT, false);
        g.drawString(font, type(kind), x, y + 12 - 1, TechPanel.TEXT_MUTED, false);
        int bx = x + nameW, bw = (int) (w * 0.28);
        TechPanel.bar(g, bx, y + 5, bw, 8, job.progress(), job.strikes() > 0 ? TechPanel.WARN : TechPanel.GOOD);
        String status = kind.training
                ? Component.translatable("data_center_addon.ai.days_left", job.daysLeft()).getString()
                : Component.translatable("data_center_addon.ai.days_served", job.daysDone(), job.days()).getString();
        int sx = bx + bw + 6;
        g.drawString(font, GuiText.fit(font, status, x + w - BUTTON_W - 6 - sx), sx, y + 6, TechPanel.TEXT_MUTED, false);
        button(g, x + w - BUTTON_W, y + 3, Component.translatable("data_center_addon.ai.cancel").getString(),
                () -> send(job, AiService.Action.CANCEL));
        if (hover(x, y, w - BUTTON_W - 4, ROW_H)) {
            tooltip = details(job, false);
        }
    }

    private void offerRow(GuiGraphics g, AiSnapshot.Job job, int x, int y, int w, int index, boolean full) {
        if (index % 2 == 1) {
            g.fill(x - 2, y, x + w + 2, y + ROW_H, STRIPE);
        }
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
                full ? null : () -> send(job, AiService.Action.ACCEPT));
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

    private void send(AiSnapshot.Job job, AiService.Action action) {
        PacketDistributor.sendToServer(new AiPayloads.Change(menu.managerPos(), job.id(), action));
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
