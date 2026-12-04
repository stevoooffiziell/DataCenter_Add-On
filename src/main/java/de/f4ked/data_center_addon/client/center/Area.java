package de.f4ked.data_center_addon.client.center;

import de.f4ked.data_center_addon.center.CenterView;
import de.f4ked.data_center_addon.client.ui.Ui;

/** One area of the Control Center: the right side of the screen while its entry is chosen. */
interface Area {
    /** Draws the area into the rectangle. */
    void render(Ui ui, CenterView view, int x, int y, int w, int h);

    /** The area was chosen in the navigation. */
    default void opened(CenterView view) {
    }

    /** The mouse wheel turned; true if the area used it. */
    default boolean scrolled(double mouseX, double mouseY, double amount) {
        return false;
    }
}
