package dannypx.foe.screens;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** A tool that has the FOE+ menu's right side to itself, under the scene, in place of a window of its own. */
interface MenuPage {
    String title();

    String blurb();

    /// The most the menu's window grows to while it's open, {w, h}; null: the menu's own size.
    default int[] most() { return null; }

    /// Opened, from its card or its key.
    void opened();

    /// Gives it its room in the menu (and the row along its foot), and returns its text boxes to add to the screen.
    List<EditBox> place(Font font, int x, int y, int w, int h, int footY);

    /// Its other widgets, after `place`.
    default List<net.minecraft.client.gui.components.AbstractWidget> more() { return List.of(); }

    /// Everything but the text boxes themselves (widgets, drawn after this).
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY);

    /// What the menu says along its foot, and how wide that can be.
    Component hint();

    int footRoom();

    boolean click(double x, double y);

    default boolean drag(double x, double y) { return false; }

    default boolean letGo(double x, double y) { return false; }

    boolean scrolled(double mx, double my, double dy);

    boolean key(KeyEvent e);
}
