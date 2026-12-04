package de.f4ked.data_center_addon.client.ui;

import com.example.datacenter.client.screen.TechPanel;

/**
 * A list that scrolls with the mouse wheel. Draw its content between {@link #begin} (which returns the y the
 * content starts at) and {@link #end} (which is told how high the content was); a thin bar on the right shows
 * where the view stands.
 */
public final class Scroll {
    private static final int STEP = Ui.ROW_H * 2;

    private int offset;
    private int content;
    private int x, y, w, h;

    /** Starts the list in the rectangle; returns the y of the content's top. */
    public int begin(Ui ui, int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        clamp();
        ui.clip(x, y, w, h);
        return y - offset;
    }

    /** Ends the list; {@code contentHeight} is how high everything drawn in it was. */
    public void end(Ui ui, int contentHeight) {
        ui.unclip();
        content = contentHeight;
        clamp();
        if (content > h) {
            int thumb = Math.max(10, h * h / content);
            int ty = y + (int) ((long) (h - thumb) * offset / Math.max(1, content - h));
            ui.graphics().fill(x + w - 2, y, x + w, y + h, Ui.STRIPE);
            ui.graphics().fill(x + w - 2, ty, x + w, ty + thumb, TechPanel.OUTLINE);
        }
    }

    /** The wheel turned over the list: true if it was over it. */
    public boolean scrolled(double mouseX, double mouseY, double amount) {
        if (mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) {
            return false;
        }
        offset -= (int) Math.round(amount * STEP);
        clamp();
        return true;
    }

    /** Back to the top. */
    public void reset() {
        offset = 0;
    }

    private void clamp() {
        offset = Math.max(0, Math.min(offset, Math.max(0, content - h)));
    }
}
