package de.f4ked.data_center_addon.client.ui;

import com.example.datacenter.client.screen.GuiText;
import com.example.datacenter.client.screen.TechPanel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The UI kit of the Control Center and every area in it: one object per screen that draws the common pieces
 * (headings, rows, buttons, bars, figures, tabs) in the colours of Data Center's panels and remembers where the
 * player can click and what to show on hover.
 * <p>
 * Drawing is immediate: each frame starts with {@link #begin}, the pieces are drawn and register their clicks
 * and tooltips, and the screen ends with {@link #finish}. {@link #click} runs what the player clicked in the
 * last frame.
 */
public final class Ui {
    public static final int CONTENT_BG = 0x40000000, STRIPE = 0x18FFFFFF, SELECTED = 0x30FFFFFF, HOVER = 0x24FFFFFF;
    public static final int BUTTON_BG = 0xFF26303A, ON_ACCENT = 0xFF101418, RULE = 0x605AB0E0, PROFIT = 0xFFFFD24A;
    public static final int LOCKED = 0xFF5C6670;
    public static final int ROW_H = 12, BUTTON_H = 14, TAB_H = 14;

    private record Click(int x, int y, int w, int h, Runnable action) {
    }

    private record Tip(int x, int y, int w, int h, List<Component> lines) {
    }

    public final Font font;
    private final List<Click> clicks = new ArrayList<>();
    private final List<Tip> tips = new ArrayList<>();
    private GuiGraphics g;
    private int mouseX, mouseY;
    /** The area clicks and tooltips are limited to (a scrolled list), or null. */
    private int @Nullable [] clip;

    public Ui(Font font) {
        this.font = font;
    }

    /** Starts a frame. */
    public void begin(GuiGraphics g, int mouseX, int mouseY) {
        this.g = g;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        clicks.clear();
        tips.clear();
        clip = null;
    }

    /** Ends a frame: draws the tooltip under the mouse, if any. */
    public void finish() {
        for (int i = tips.size() - 1; i >= 0; i--) {
            Tip t = tips.get(i);
            if (inside(t.x, t.y, t.w, t.h)) {
                g.renderComponentTooltip(font, t.lines, mouseX, mouseY);
                return;
            }
        }
    }

    public GuiGraphics graphics() {
        return g;
    }

    /** Runs what was clicked in the last frame; true if something was. */
    public boolean click(double x, double y) {
        for (int i = clicks.size() - 1; i >= 0; i--) {
            Click c = clicks.get(i);
            if (x >= c.x && x < c.x + c.w && y >= c.y && y < c.y + c.h) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
                c.action.run();
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ mouse and regions

    public boolean hover(int x, int y, int w, int h) {
        return inside(x, y, w, h);
    }

    private boolean inside(int x, int y, int w, int h) {
        if (clip != null && (mouseX < clip[0] || mouseX >= clip[2] || mouseY < clip[1] || mouseY >= clip[3])) {
            return false;
        }
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /** Makes the rectangle clickable. */
    public void onClick(int x, int y, int w, int h, Runnable action) {
        int[] c = clip;
        if (c != null) {
            int x0 = Math.max(x, c[0]), y0 = Math.max(y, c[1]), x1 = Math.min(x + w, c[2]), y1 = Math.min(y + h, c[3]);
            if (x1 <= x0 || y1 <= y0) {
                return;
            }
            clicks.add(new Click(x0, y0, x1 - x0, y1 - y0, action));
        } else {
            clicks.add(new Click(x, y, w, h, action));
        }
    }

    /** Shows {@code lines} while the mouse is over the rectangle. */
    public void tip(int x, int y, int w, int h, List<Component> lines) {
        if (!lines.isEmpty() && inside(x, y, w, h)) {
            tips.add(new Tip(x, y, w, h, lines));
        }
    }

    public void tip(int x, int y, int w, int h, Component line) {
        tip(x, y, w, h, List.of(line));
    }

    /** Draws only inside the rectangle (and takes clicks only there) until {@link #unclip}. */
    public void clip(int x, int y, int w, int h) {
        g.enableScissor(x, y, x + w, y + h);
        clip = new int[] {x, y, x + w, y + h};
    }

    public void unclip() {
        g.disableScissor();
        clip = null;
    }

    // ------------------------------------------------------------------ text

    public void text(String text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    public void text(Component text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    /** Text cut to {@code w} pixels with an ellipsis. */
    public void text(String text, int x, int y, int w, int color) {
        g.drawString(font, GuiText.fit(font, text, w), x, y, color, false);
    }

    public void right(String text, int right, int y, int color) {
        g.drawString(font, text, right - font.width(text), y, color, false);
    }

    public void center(String text, int centerX, int y, int color) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    /** Text broken into lines of at most {@code w} pixels; returns the y below it. */
    public int wrap(Component text, int x, int y, int w, int color) {
        for (FormattedCharSequence line : font.split(text, w)) {
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    /** How many pixels high {@link #wrap} would be. */
    public int wrapHeight(Component text, int w) {
        return font.split(text, w).size() * 10;
    }

    // ------------------------------------------------------------------ pieces

    /** The dark field the content of an area sits on. */
    public void panel(int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, CONTENT_BG);
    }

    /** A section heading with a rule below; returns the y below it. */
    public int heading(Component text, int x, int y, int w) {
        g.drawString(font, text, x, y, TechPanel.ACCENT, false);
        g.fill(x, y + 10, x + w, y + 11, RULE);
        return y + 15;
    }

    /** A heading with a figure on the right. */
    public int heading(Component text, String right, int x, int y, int w) {
        right(right, x + w, y, TechPanel.TEXT_MUTED);
        return heading(text, x, y, w);
    }

    /** Every other row a little lighter. */
    public void stripe(int x, int y, int w, int h, int index) {
        if (index % 2 == 1) {
            g.fill(x - 2, y, x + w + 2, y + h, STRIPE);
        }
    }

    /**
     * A button; {@code action} null draws it disabled. {@code tip} is shown on hover (why it is disabled, or
     * what it does). Returns its width.
     */
    public int button(String label, int x, int y, int w, @Nullable Runnable action, @Nullable List<Component> tip) {
        boolean over = inside(x, y, w, BUTTON_H);
        boolean hot = action != null && over;
        g.fill(x, y, x + w, y + BUTTON_H, hot ? TechPanel.ACCENT : BUTTON_BG);
        g.drawCenteredString(font, GuiText.fit(font, label, w - 4), x + w / 2, y + 3,
                hot ? ON_ACCENT : action == null ? TechPanel.TEXT_MUTED : TechPanel.TEXT);
        if (action != null) {
            onClick(x, y, w, BUTTON_H, action);
        }
        if (tip != null) {
            tip(x, y, w, BUTTON_H, tip);
        }
        return w;
    }

    /** A button as wide as its label. */
    public int button(String label, int x, int y, @Nullable Runnable action) {
        return button(label, x, y, font.width(label) + 12, action, null);
    }

    /** A bar filled to {@code share} (0 to 1). */
    public void bar(int x, int y, int w, int h, double share, int color) {
        TechPanel.bar(g, x, y, w, h, (float) Math.max(0, Math.min(1, share)), color);
    }

    /**
     * A figure with its label above: label muted, value large enough to read at a glance. Returns the height.
     */
    public int figure(Component label, String value, int x, int y, int w, int color) {
        g.fill(x, y, x + w, y + 26, CONTENT_BG);
        g.drawString(font, GuiText.fit(font, label.getString(), w - 8), x + 4, y + 4, TechPanel.TEXT_MUTED, false);
        g.drawString(font, GuiText.fit(font, value, w - 8), x + 4, y + 15, color, false);
        return 26;
    }

    /** A small coloured tag with text, e.g. a badge with a count. Returns its width. */
    public int badge(String text, int x, int y, int bg, int fg) {
        int w = font.width(text) + 6;
        g.fill(x, y, x + w, y + 10, bg);
        g.drawString(font, text, x + 3, y + 1, fg, false);
        return w;
    }

    /**
     * A row of tabs; the selected one joins the panel below. {@code select} is told the index clicked. Returns
     * the y below the tabs.
     */
    public int tabs(List<Component> labels, int selected, int x, int y, int w, java.util.function.IntConsumer select) {
        int n = labels.size();
        int tw = Math.min(110, w / Math.max(1, n));
        for (int i = 0; i < n; i++) {
            int tx = x + i * tw;
            boolean active = i == selected;
            boolean over = inside(tx, y, tw - 2, TAB_H);
            g.fill(tx, y, tx + tw - 2, y + TAB_H, active ? CONTENT_BG : over ? HOVER : BUTTON_BG);
            if (active) {
                g.fill(tx, y, tx + tw - 2, y + 1, TechPanel.ACCENT);
            }
            g.drawCenteredString(font, GuiText.fit(font, labels.get(i).getString(), tw - 6), tx + (tw - 2) / 2, y + 3,
                    active ? TechPanel.TEXT : TechPanel.TEXT_MUTED);
            int index = i;
            if (!active) {
                onClick(tx, y, tw - 2, TAB_H, () -> select.accept(index));
            }
        }
        return y + TAB_H;
    }

    /** "✔" or "✘" with the goal text and its bar; returns the y below. */
    public int progress(Component label, String value, double share, boolean met, int x, int y, int w) {
        int color = met ? TechPanel.GOOD : TechPanel.TEXT;
        g.drawString(font, met ? "✔" : "•", x, y, met ? TechPanel.GOOD : TechPanel.TEXT_MUTED, false);
        int valueW = font.width(value);
        g.drawString(font, GuiText.fit(font, label.getString(), w - valueW - 18), x + 10, y, color, false);
        right(value, x + w, y, met ? TechPanel.GOOD : TechPanel.TEXT_MUTED);
        bar(x + 10, y + 10, w - 10, 3, share, met ? TechPanel.GOOD : TechPanel.ACCENT);
        return y + 17;
    }
}
