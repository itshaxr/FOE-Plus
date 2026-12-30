package dannypx.foe.screens.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

/**
 * FOE+'s flat button for the Sort panel beside chests and the vault: a dark fill with a dark edge and a lighter line
 * along its top, its label centred, no shadow. Each look has its colours; hovered, the fill lightens.
 */
public class FlatButton extends Button {
    /// {fill, top line, edge, label}; hovered fill; label when it can't be clicked.
    public enum Look {
        /// a sort
        SORT(0xFF2F3A34, 0xFF4A5A50, 0xFF121815, 0xFFE8F0EA),
        /// a tab that isn't picked
        TAB(0xFF1E2622, 0xFF2A332E, 0xFF121815, 0xFF9FB0A6),
        /// the picked tab
        TAB_ON(0xFF4E7A3A, 0xFF6FA055, 0xFF121815, 0xFFFFFFFF),
        /// Save Layout
        SAVE(0xFF3A3322, 0xFF5A4E33, 0xFF17130B, 0xFFF4D58D);

        final int fill, top, edge, text;

        Look(int fill, int top, int edge, int text) {
            this.fill = fill;
            this.top = top;
            this.edge = edge;
            this.text = text;
        }
    }

    private Look look;

    public FlatButton(int x, int y, int w, int h, Component label, Look look, OnPress onPress) {
        super(x, y, w, h, label, onPress, DEFAULT_NARRATION);
        this.look = look;
    }

    public void setLook(Look look) {
        this.look = look;
    }

    @Override
    protected void extractContents(@NotNull GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        boolean hot = active && isHoveredOrFocused() && look != Look.TAB_ON;
        g.fill(x, y, x + w, y + h, look.edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hot ? lighter(look.fill) : look.fill);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, hot ? lighter(look.top) : look.top);
        Font font = Minecraft.getInstance().font;
        Component label = getMessage();
        int tw = font.width(label);
        g.text(font, label, x + (w - tw) / 2 + (w - tw) % 2, y + (h - 8) / 2 + 1, hot ? 0xFFFFFFFF : look.text, false);
    }

    private static int lighter(int argb) {
        int r = Math.min(255, (argb >> 16 & 255) + 22), gr = Math.min(255, (argb >> 8 & 255) + 22), b = Math.min(255, (argb & 255) + 22);
        return 0xFF000000 | r << 16 | gr << 8 | b;
    }
}
