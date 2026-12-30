package dannypx.foe.screens.widget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The Sort panel's box (behind its buttons): a dark panel with a thin edge, its title in a band at the top, and a
 * small hint under a line at the bottom. Added before its buttons so it's drawn under them; it takes no clicks.
 */
public class SortPanelWidget extends AbstractWidget {
    public static final int EDGE = 0xFF2B3440, BODY = 0xF010161B, BAND = 0xFF161C24, RULE = 0xFF1E262E, TITLE = 0xFFF2E6C8, HINT = 0xFF9AA5B1;
    public static final int HEAD = 14;
    private static final float SMALL = 0.75f;
    private final String hint;
    private int hintTop;

    /// `hintTop`: where the line over the hint is (from the panel's top).
    public SortPanelWidget(int x, int y, int width, int height, Component title, String hint, int hintTop) {
        super(x, y, width, height, title);
        this.active = false;
        this.hint = hint;
        this.hintTop = hintTop;
    }

    /// Moves the line over the hint and makes the panel this tall (the tab picked has fewer or more buttons).
    public void layout(int hintTop, int height) {
        this.hintTop = hintTop;
        this.setHeight(height);
    }

    /// The hint's lines at this width.
    public static List<FormattedCharSequence> lines(String hint, int width) {
        return Minecraft.getInstance().font.split(Component.literal(hint), Math.round((width - 8) / SMALL));
    }

    /// How tall the hint is at this width (its line and lines).
    public static int hintHeight(String hint, int width) {
        return 4 + lines(hint, width).size() * 7 + 3;
    }

    @Override
    protected void extractWidgetRenderState(@NotNull GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        Font font = Minecraft.getInstance().font;
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BODY);
        g.fill(x + 1, y + 1, x + w - 1, y + HEAD, BAND);
        g.fill(x + 1, y + HEAD, x + w - 1, y + HEAD + 1, EDGE);
        Component title = getMessage().copy().withStyle(net.minecraft.ChatFormatting.BOLD);
        g.text(font, title, x + (w - font.width(title)) / 2, y + 3, TITLE, false);
        if (hint == null || hint.isEmpty()) return;
        g.fill(x + 1, y + hintTop, x + w - 1, y + hintTop + 1, RULE);
        int ly = y + hintTop + 4;
        for (FormattedCharSequence line : lines(hint, w)) {
            g.pose().pushMatrix();
            g.pose().translate(x + 4, ly);
            g.pose().scale(SMALL, SMALL);
            g.text(font, line, 0, 0, HINT, false);
            g.pose().popMatrix();
            ly += 7;
        }
    }

    @Override
    public boolean mouseClicked(@NotNull MouseButtonEvent event, boolean doubled) {
        return false;
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput output) {}
}
