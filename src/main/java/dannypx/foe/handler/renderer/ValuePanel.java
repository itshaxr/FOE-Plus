package dannypx.foe.handler.renderer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The Value panel right of a chest, the vault or a baitbox's Package: one box with a section for the fish (the chest
 * and your inventory) and one for the bait (by rarity), each with its total, and the two added up when both show.
 * One line per row (its marker, name, a small count, its worth on the right), so it stays as short as the menu.
 */
final class ValuePanel {
    private ValuePanel() {}

    /// A section: its heading ("FISH"), rows and total.
    record Section(String name, List<ValueBox.Row> rows, double total) {}

    static final int PAD = 5, MARK = 2, GAP = 10, HEAD = 14, LABEL = 11, ROW = 11, TOTAL = 13, ALL = 14, MIN_W = 124;
    private static final float SMALL = 0.75f;
    private static final int EDGE = 0xFF2B3440, BODY = 0xF00E1217, BAND = 0xFF161C24, RULE = 0xFF1E262E, LABEL_C = 0xFF9AA5B1,
            COUNT_C = 0xFF8A93A0, TOTAL_C = 0xFFAAB2BC, MONEY = 0xFFFFAA00, GREEN = 0xFF55FF55, TITLE = 0xFFF2E6C8, ALL_BAND = 0xFF131A20;

    /// Short money: "$2.28M", "$2.2M", "$600K", "$18.3K", "$950".
    static String money(double v) {
        if (v >= 1_000_000_000) return "$" + trim(v / 1e9, 2) + "B";
        if (v >= 1_000_000) return "$" + trim(v / 1e6, 2) + "M";
        if (v >= 100_000) return "$" + trim(v / 1e3, 0) + "K";
        if (v >= 1_000) return "$" + trim(v / 1e3, 1) + "K";
        return "$" + Math.round(v);
    }

    private static String trim(double v, int places) {
        String s = String.format(java.util.Locale.ROOT, "%." + places + "f", v);
        return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
    }

    /// "Fish total", "Bait total".
    private static String totalLabel(Section s) {
        return s.name().charAt(0) + s.name().substring(1).toLowerCase(java.util.Locale.ROOT) + " total";
    }

    static int width(List<Section> sections, Component title) {
        Font font = Minecraft.getInstance().font;
        int w = font.width(title.copy().withStyle(ChatFormatting.BOLD)) + PAD * 2 + 8;
        for (Section s : sections) {
            for (ValueBox.Row r : s.rows()) {
                int left = font.width(r.name()) + 3 + Math.round(font.width(r.count()) * SMALL);
                w = Math.max(w, PAD + MARK + 4 + left + GAP + font.width(r.money()) + PAD);
            }
            w = Math.max(w, PAD + font.width(totalLabel(s)) + GAP + font.width(money(s.total())) + PAD);
        }
        return Math.max(MIN_W, w);
    }

    static int height(List<Section> sections) {
        int h = HEAD + 1;
        for (Section s : sections) h += LABEL + s.rows().size() * ROW + TOTAL + 1;
        if (sections.size() > 1) h += ALL;
        return h + 1;
    }

    static void draw(GuiGraphics g, int x, int top, Component title, List<Section> sections) {
        if (sections.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        int w = width(sections, title), h = height(sections);
        g.fill(x, top, x + w, top + h, EDGE);
        g.fill(x + 1, top + 1, x + w - 1, top + h - 1, BODY);
        g.fill(x + 1, top + 1, x + w - 1, top + HEAD, BAND);
        g.fill(x + 1, top + HEAD, x + w - 1, top + HEAD + 1, EDGE);
        Component head = title.copy().withStyle(ChatFormatting.BOLD);
        g.drawString(font, head, x + (w - font.width(head)) / 2, top + 3, TITLE, false);

        int y = top + HEAD + 1;
        double all = 0;
        for (int i = 0; i < sections.size(); i++) {
            Section s = sections.get(i);
            all += s.total();
            small(g, font, Component.literal(s.name()), x + PAD, y + 3, LABEL_C);
            y += LABEL;
            for (ValueBox.Row r : s.rows()) {
                int mark = (r.color() & 0xFFFFFF) == 0xFFFFFF ? 0xFFEEF0F2 : 0xFF000000 | r.color();
                g.fill(x + PAD, y + 1, x + PAD + MARK, y + ROW - 2, mark);
                int tx = x + PAD + MARK + 4;
                g.drawString(font, r.name(), tx, y + 1, 0xFFFFFFFF, false);
                small(g, font, r.count(), tx + font.width(r.name()) + 3, y + 3, COUNT_C);
                g.drawString(font, r.money(), x + w - PAD - font.width(r.money()), y + 1, MONEY, false);
                y += ROW;
            }
            g.drawString(font, totalLabel(s), x + PAD, y + 3, TOTAL_C, false);
            String t = money(s.total());
            g.drawString(font, t, x + w - PAD - font.width(t), y + 3, GREEN, false);
            y += TOTAL;
            // a line under each section
            g.fill(x + 1, y, x + w - 1, y + 1, i == sections.size() - 1 && sections.size() > 1 ? EDGE : RULE);
            y += 1;
        }
        if (sections.size() > 1) {
            // the fish and the bait added up
            g.fill(x + 1, y, x + w - 1, top + h - 1, ALL_BAND);
            g.drawString(font, Component.literal("ALL").withStyle(ChatFormatting.BOLD), x + PAD, y + 3, TITLE, false);
            String t = money(all);
            g.drawString(font, Component.literal(t).withStyle(ChatFormatting.BOLD), x + w - PAD - font.width(Component.literal(t).withStyle(ChatFormatting.BOLD)), y + 3, GREEN, false);
        }
    }

    private static void small(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(SMALL, SMALL);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popMatrix();
    }

    /// The fish section: the menu's fish and yours.
    static Section fish(FishValueBox.Totals t, String what) {
        List<ValueBox.Row> rows = List.of(
                new ValueBox.Row(0x55C8FF, Component.literal(what).withColor(0xF2F2F2),
                        Component.literal(t.chestCount() + " fish"), Component.literal(money(t.chest()))),
                new ValueBox.Row(0xB0B8C4, Component.literal("Inventory").withColor(0xF2F2F2),
                        Component.literal(t.mineCount() + " fish"), Component.literal(money(t.mine()))));
        return new Section("FISH", rows, t.chest() + t.mine());
    }

    /// The bait section: each rarity there is bait of, or null when there's none.
    static Section bait(long[] got, long[] worth) {
        List<Integer> rs = BaitValueBox.rows(got);
        if (rs.isEmpty()) return null;
        List<ValueBox.Row> rows = new ArrayList<>();
        double total = 0;
        for (int r : rs) {
            total += worth[r];
            rows.add(new ValueBox.Row(BaitValueBox.COLORS[r], Component.literal(BaitValueBox.NAMES[r]).withColor(BaitValueBox.COLORS[r]),
                    Component.literal(String.format(java.util.Locale.ROOT, "%,d", got[r])),
                    Component.literal(money(worth[r]))));
        }
        return new Section("BAIT", rows, total);
    }
}
