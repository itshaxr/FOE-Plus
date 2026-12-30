package dannypx.foe.screens.element.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.ArrayList;
import java.util.List;

/**
 * Tooltips on the HUD panels: a line that carries a hover text (the contest's other best baits) shows it when the
 * mouse is over it, while a screen with a cursor is open over the HUD (chat). Panels note where they drew such
 * lines each frame; the screen draws the tooltip after itself.
 */
public final class HudHover {
    private HudHover() {}

    /// One line drawn this frame: where (in GUI pixels), the scale it was drawn at, and the line.
    record Spot(float x, float y, float w, float h, float scale, Component line) {}

    private static final List<Spot> spots = new ArrayList<>();
    private static long frameNs = 0L;
    private static final long FRESH_NS = 250_000_000L;

    /// Package-private for tests: the line has a hover text somewhere in it.
    static boolean hasHover(Component line) {
        return line.visit((style, str) -> style.getHoverEvent() instanceof HoverEvent.ShowText
                ? java.util.Optional.of(Boolean.TRUE) : java.util.Optional.empty(), Style.EMPTY).isPresent();
    }

    /// The HUD is about to be drawn again: last frame's lines are gone. (Guessing a new frame from the time between
    /// lines, and emptying the list when it got long, sometimes emptied it part way through a frame, after the
    /// Contest panel's line: its tooltip then went for a frame, about once a second.)
    public static void newFrame() {
        spots.clear();
    }

    /// Called by a panel for each line it draws with a hover text: at (x, y) in the panel's own pixels, scaled.
    static void note(int x, int y, int w, int h, float scale, Component line) {
        frameNs = System.nanoTime();
        if (spots.size() >= 256) return;   // (never this many in one frame)
        spots.add(new Spot(x * scale, y * scale, w * scale, h * scale, scale, line));
    }

    /// Package-private for tests: the hover text under the mouse among these spots, or null.
    static Component textAt(List<Spot> in, double mouseX, double mouseY, Font font) {
        for (Spot s : in) {
            if (mouseX < s.x() || mouseX >= s.x() + s.w() || mouseY < s.y() - 1 || mouseY >= s.y() + s.h()) continue;
            // the whole line answers, so the small "+3" is as easy to hover as the bait
            Component[] found = {null};
            s.line().visit((style, str) -> {
                if (found[0] == null && style.getHoverEvent() instanceof HoverEvent.ShowText show) found[0] = show.value();
                return java.util.Optional.empty();
            }, Style.EMPTY);
            if (found[0] != null) return found[0];
        }
        return null;
    }

    /// A long tooltip shows this many lines under its title at a time; the mouse wheel scrolls the rest.
    static final int WINDOW = 10;
    /// Which tooltip is scrolled (its first line), and how far.
    private static String scrolledFor = "";
    private static int scroll = 0;

    /// Package-private for tests: the lines shown for a tooltip: its title, a window of the rest from `from`, and a
    /// footer saying where in the list it is, when there's more than fits.
    static List<net.minecraft.util.FormattedCharSequence> window(List<net.minecraft.util.FormattedCharSequence> all, int from) {
        if (all.size() <= WINDOW + 1) return all;
        int body = all.size() - 1;
        int top = Math.max(0, Math.min(from, body - WINDOW));
        List<net.minecraft.util.FormattedCharSequence> out = new ArrayList<>(all.subList(0, 1));
        out.addAll(all.subList(1 + top, 1 + top + WINDOW));
        String arrows = (top > 0 ? "▲" : "  ") + (top + WINDOW < body ? "▼" : "  ");
        out.add(Component.literal(arrows + " " + (top + 1) + "–" + (top + WINDOW) + " of " + body + " · scroll for more")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY).getVisualOrderText());
        return out;
    }

    private static Component under(double mouseX, double mouseY) {
        if (spots.isEmpty() || System.nanoTime() - frameNs > FRESH_NS) return null;
        return textAt(spots, mouseX, mouseY, Minecraft.getInstance().font);
    }

    private static int scrollOf(Component text) {
        String key = text.getString().split("[\\n:]", 2)[0];   // the title, not its count
        if (!key.equals(scrolledFor)) { scrolledFor = key; scroll = 0; }
        return scroll;
    }

    /// The mouse wheel over a long tooltip scrolls it; true when it did (so chat doesn't scroll too).
    public static boolean onScroll(double mouseX, double mouseY, double amount) {
        Component text = under(mouseX, mouseY);
        if (text == null || amount == 0) return false;
        int lines = Minecraft.getInstance().font.split(text, 220).size() - 1;
        if (lines <= WINDOW) return false;
        int at = scrollOf(text);
        scroll = Math.max(0, Math.min(lines - WINDOW, at + (amount > 0 ? -1 : 1)));
        return true;
    }

    /// Draws the tooltip of the line under the mouse, if any. Hooked after every screen's own drawing.
    public static void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Component text = under(mouseX, mouseY);
        if (text == null) return;
        Font font = Minecraft.getInstance().font;
        List<ClientTooltipComponent> parts = new ArrayList<>();
        for (var line : window(font.split(text, 220), scrollOf(text))) parts.add(ClientTooltipComponent.create(line));
        g.nextStratum();
        g.tooltip(font, parts, mouseX, mouseY, DefaultTooltipPositioner.INSTANCE, null, true);
    }
}
