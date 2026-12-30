package dannypx.foe.helper;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import dannypx.foe.type.StringStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.CommonColors;
import org.joml.Matrix3x2f;

public class GuiGraphicsHelper {
    /// A one-character icon (a symbol or a coloured emoji) drawn exactly centred on (cx, cy), with its shadow. Text
    /// is measured with the gap after it, and half pixels count, so it doesn't sit a pixel off to one side.
    public static void drawCentredIcon(GuiGraphicsExtractor g, Font font, Component icon, float cx, float cy, int colour) {
        float w = Math.max(1, font.width(icon) - 1);
        String text = icon.getString();
        boolean picture = !text.isEmpty() && text.codePointAt(0) >= 0x1F000;
        // a letter's ink is 7 high from its top; a coloured emoji is drawn a pixel higher than that (measured on
        // the buttons: it came out a pixel above the middle), so it goes a pixel lower
        float x = cx - w / 2f, y = cy - (picture ? 2.5f : 3.5f);
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        g.pose().pushMatrix();
        g.pose().translate(x - ix, y - iy);
        // a coloured emoji gets no shadow: a darkened copy of the picture one pixel down and right only smudges it
        g.text(font, icon, ix, iy, colour, !picture);
        g.pose().popMatrix();
    }

    public static void drawString(GuiGraphicsExtractor guiGraphics, Font font, Component component, int x, int y, StringStyle... stringStyles) {
        EnumSet<StringStyle> styles = stringStyles.length == 0
                ? EnumSet.noneOf(StringStyle.class)
                : EnumSet.copyOf(Arrays.asList(stringStyles));
        drawString(guiGraphics, font, component, x, y, styles);
    }

    /// Each piece of the text in its own style, the component's own text first and then its siblings (each taking
    /// its parent's style where it has none of its own). Only the siblings were drawn before, so a name whose text
    /// sat in the component itself (a fish's, since a server update) came out as just its last piece, a letter.
    private static int drawString(GuiGraphicsExtractor guiGraphics, Font font, Component component, int x, int y, EnumSet<StringStyle> styles) {
        int[] at = {x};
        component.visit((style, text) -> {
            if (!text.isEmpty()) at[0] = drawGlyphs(guiGraphics, font, text, at[0], y, style, styles);
            return Optional.empty();
        }, Style.EMPTY);
        return at[0];
    }

    private static int drawGlyphs(GuiGraphicsExtractor guiGraphics, Font font, String text, int x, int y, Style style, EnumSet<StringStyle> styles) {
        boolean shadow = styles.contains(StringStyle.SHADOW);
        boolean middle = styles.contains(StringStyle.MIDDLE);
        boolean hasCustomFont = styles.contains(StringStyle.HAS_CUSTOM_FONT);
        boolean smallCaps = styles.contains(StringStyle.SMALL_CAPS);

        Deque<Character> characters = text.chars()
                .mapToObj(c -> (char) c)
                .collect(Collectors.toCollection(ArrayDeque::new));

        while (!characters.isEmpty()) {
            String glyph = popNextGlyph(characters);
            if (smallCaps) {
                glyph = TextHelper.smallCaps(glyph);
            }

            int cWidth = font.width(Component.literal(glyph).setStyle(style));
            int yAdjust = computeYAdjustment(glyph, middle, hasCustomFont, smallCaps);

            guiGraphics.guiRenderState.addText(
                    new GuiTextRenderState(
                            font,
                            Component.literal(glyph).setStyle(style).getVisualOrderText(),
                            new Matrix3x2f(guiGraphics.pose()),
                            x, y - yAdjust, CommonColors.WHITE,
                            0, shadow, false, guiGraphics.scissorStack.peek()
                    )
            );

            x += cWidth;
        }

        return x;
    }

    private static int computeYAdjustment(String glyph, boolean middle, boolean hasCustomFont, boolean smallCaps) {
        int translateY = middle ? -1 : 0;
        int offsetY = 0;

        if (glyph.length() == 1) {
            char c = glyph.charAt(0);
            if (TextHelper.isSmallNumber(c)) {
                offsetY = 1;
            } else if (hasCustomFont && smallCaps && TextHelper.isRank(c)) {
                offsetY = -1;
            } else if (TextHelper.isSmallLetter(c) || (hasCustomFont && TextHelper.isCustomFont(c))) {

            } else {
                translateY = 0;
            }
        }

        return offsetY - translateY;
    }

    private static String popNextGlyph(Deque<Character> characters) {
        if (characters.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        char first = characters.pollFirst();
        sb.append(first);

        if (Character.isHighSurrogate(first) && !characters.isEmpty() && Character.isLowSurrogate(characters.peekFirst())) {
            sb.append(characters.pollFirst());
        }

        while (!characters.isEmpty()) {
            char next = characters.peekFirst();
            int codePoint = (Character.isHighSurrogate(next) && characters.size() > 1 && Character.isLowSurrogate(peekSecond(characters)))
                    ? Character.toCodePoint(next, peekSecond(characters))
                    : next;

            boolean isModifier = next == '\uFE0F' || next == '\uFE0E' || next == '\u200D'
                    || (codePoint >= 0x1_F3FB && codePoint <= 0x1F3FF);

            if (!isModifier) break;

            sb.append(characters.pollFirst());
            if (Character.isSupplementaryCodePoint(codePoint)) {
                sb.append(characters.pollFirst());
            }
        }
        return sb.toString();
    }

    private static Character peekSecond(Deque<Character> characters) {
        Iterator<Character> it = characters.iterator();
        it.next();
        return it.next();
    }

    /// A left-to-right gradient as one vertical gradient turned on its side (one draw instead of
    /// one per column of pixels).
    public static void drawHorizontalGradient(GuiGraphicsExtractor guiGraphics, int x1, int y1, int x2, int y2, int leftColor, int rightColor) {
        int width = x2 - x1, height = y2 - y1;
        if (width <= 0 || height <= 0) return;
        guiGraphics.pose().pushMatrix();
        try {
            guiGraphics.pose().translate(x1, y2);
            guiGraphics.pose().rotate((float) (-Math.PI / 2));
            guiGraphics.fillGradient(0, 0, height, width, leftColor, rightColor);
        } finally {
            guiGraphics.pose().popMatrix();
        }
    }

    /// A 1px line as one thin rectangle turned to point from (x1, y1) to (x2, y2) (one draw
    /// instead of one per pixel).
    public static void drawLine(GuiGraphicsExtractor guiGraphics,
                                int x1, int y1,
                                int x2, int y2,
                                int color) {
        int dx = x2 - x1, dy = y2 - y1;
        if (dx == 0 || dy == 0) {
            guiGraphics.fill(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2) + 1, Math.max(y1, y2) + 1, color);
            return;
        }
        float length = (float) Math.hypot(dx, dy);
        guiGraphics.pose().pushMatrix();
        try {
            guiGraphics.pose().translate(x1 + 0.5f, y1 + 0.5f);
            guiGraphics.pose().rotate((float) Math.atan2(dy, dx));
            guiGraphics.fill(0, -1, Math.round(length) + 1, 0, color);
        } finally {
            guiGraphics.pose().popMatrix();
        }
    }

    /// An item's own tooltip, drawn now (not queued for the frame): a screen drawn over a menu after the
    /// menu's tooltips were already drawn still shows the item's tooltip, in the item's own frame.
    public static void itemTooltipNow(GuiGraphicsExtractor g, Font font, net.minecraft.world.item.ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) return;
        var mc = net.minecraft.client.Minecraft.getInstance();
        dannypx.foe.handler.renderer.SkinTooltip.hover(stack);
        List<net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent> lines = new ArrayList<>();
        for (Component c : net.minecraft.client.gui.screens.Screen.getTooltipFromItem(mc, stack))
            lines.add(net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(c.getVisualOrderText()));
        stack.getTooltipImage().ifPresent(img -> lines.add(lines.isEmpty() ? 0 : 1, net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent.create(img)));
        if (lines.isEmpty()) return;
        g.nextStratum();
        g.tooltip(font, lines, x, y, net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner.INSTANCE,
                stack.get(net.minecraft.core.component.DataComponents.TOOLTIP_STYLE), true);
    }
}
