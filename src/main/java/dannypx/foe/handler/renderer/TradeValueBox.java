package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.BaitboxHandler;
import dannypx.foe.handler.store.PetPrices;
import dannypx.foe.item.PetTagObject;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.ValidateItem;
import dannypx.foe.screens.element.hud.PetPanelElement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * On a trade ("Trade with MarcyPoro"): what each side puts in is worth, in a box beside its half of the menu. Your
 * side (the left four columns) on the left, theirs (the right four) on the right: fish at their sell value, bait and
 * lures at your bait prices, pets at your pet prices (a range), money offered, and how many other things there are;
 * under theirs, what you gain or lose by it. Estimates, from your own prices.
 */
public final class TradeValueBox {
    private TradeValueBox() {}

    static final int W = 140, ROW = 12;

    /// What one side puts in: fish, bait, pets (low and high), money, and how many other things.
    static final class Side {
        double fish;
        int fishCount;
        long bait;
        int baitCount;
        long petLow, petHigh;
        int petCount;
        long money;
        int other;
        /// Shards, amulets, cryptid items and chummers you've priced (Bait & Item Prices).
        long items;
        int itemCount;

        long low() {
            return Math.round(fish) + bait + petLow + money + items;
        }

        long high() {
            return Math.round(fish) + bait + petHigh + money + items;
        }

        boolean empty() {
            return fishCount + baitCount + petCount + other + itemCount == 0 && money == 0;
        }
    }

    /// Package-private for tests: the trade's other player ("Trade with MarcyPoro" → "MarcyPoro"), or null when the
    /// menu isn't a trade.
    public static String partner(String title) {
        if (title == null) return null;
        String t = title.replaceAll("§.", "").trim();
        if (!t.regionMatches(true, 0, "Trade with ", 0, "Trade with ".length())) return null;
        String name = t.substring("Trade with ".length()).trim();
        return name.isEmpty() ? null : name;
    }

    /// Package-private for tests: "$1,500" in a line → 1500 ("$2.5M" → 2,500,000), or -1.
    public static long dollars(String line) {
        if (line == null) return -1;
        var m = java.util.regex.Pattern.compile("\\$\\s?([0-9][0-9,]*(?:\\.[0-9]+)?)\\s?([kKmMbB])?").matcher(line);
        if (!m.find()) return -1;
        double v = Double.parseDouble(m.group(1).replace(",", ""));
        String u = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
        v *= switch (u) { case "k" -> 1e3; case "m" -> 1e6; case "b" -> 1e9; default -> 1; };
        return Math.round(v);
    }

    private static final java.util.regex.Pattern MONEY = java.util.regex.Pattern.compile(
            "^\\s*Money:\\s*\\$?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([A-Za-z]*)\\.?\\s*$");

    /// Package-private for tests: the trade's money button's amount ("Money: 100" → 100, "Money: 1.5K" → 1500,
    /// "Money: 6MIO" → 6000000: the server writes millions as MIO), or -1 for anything else.
    public static long moneyOf(String name) {
        if (name == null) return -1;
        var m = MONEY.matcher(name);
        if (!m.matches()) return -1;
        double v = Double.parseDouble(m.group(1).replace(",", ""));
        String u = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
        double times = switch (u) {
            case "" -> 1;
            case "k", "thousand" -> 1e3;
            case "m", "mio", "mil", "mill", "mn", "million", "millions" -> 1e6;
            case "b", "bil", "bn", "mrd", "billion", "billions" -> 1e9;
            case "t", "tril", "trillion" -> 1e12;
            default -> -1;
        };
        if (times < 0) return -1;
        return Math.round(v * times);
    }

    static Side[] read(AbstractContainerScreen<?> screen) {
        Side you = new Side(), them = new Side();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            int i = slot.getContainerSlot();
            int col = i % 9;
            if (col == 4) continue;
            ItemStack st = slot.getItem();
            if (st.isEmpty()) continue;
            add(col < 4 ? you : them, st);
        }
        return new Side[]{you, them};
    }

    private static void add(Side side, ItemStack st) {
        var fish = ValidateItem.isFish(st);
        if (fish.value1()) {
            side.fish += fish.value2().getSellValue() * Math.max(1, st.getCount());
            side.fishCount += st.getCount();
            return;
        }
        long bait = BaitboxHandler.stackValue(st);
        if (bait >= 0) {
            side.bait += bait;
            side.baitCount += BaitboxHandler.countOf(st);
            return;
        }
        // a shard, an amulet, a cryptid item or a chummer, at your price (one without a price is under Other)
        long item = dannypx.foe.handler.store.ItemPrices.stackValue(st);
        if (item >= 0) {
            side.items += item;
            side.itemCount += st.getCount();
            return;
        }
        var pet = ValidateItem.isPet(st);
        if (pet.value1()) {
            long[] p = petPrice(pet.value2());
            side.petCount++;
            if (p != null) {
                side.petLow += p[0];
                side.petHigh += p[1];
            }
            return;
        }
        // the trade's money button: "Money: 100" ("Money: 1.5K")
        long offered = moneyOf(st.getHoverName().getString());
        if (offered >= 0) {
            side.money += offered;
            return;
        }
        // money offered: the trade's own item, its amount in its name or text
        TagObject server = ValidateItem.isType(st).value1() ? ValidateItem.isType(st).value2() : null;
        if (server == null) {
            long d = dollars(st.getHoverName().getString());
            var lore = st.get(DataComponents.LORE);
            if (d < 0 && lore != null) for (Component l : lore.lines()) { d = dollars(l.getString()); if (d >= 0) break; }
            if (d > 0) side.money += d;
            return;      // the menu's own buttons and panes
        }
        side.other += st.getCount();
    }

    /// A pet's price on your pet price sheet: {low, high}, or null when it can't be priced.
    public static long[] petPrice(PetTagObject pet) {
        try {
            int row = PetPrices.rowFor(pet.getTotalPercent() * 100.0);
            int rarity = PetPrices.rarityIndex(PetPanelElement.rarityOf(pet));
            if (row < 0 || rarity < 0) return null;
            boolean[] max = PetPanelElement.maxedLuckScale(pet);
            return PetPrices.price(row, rarity, max[0], max[1]);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /// "$45K", "$1.25M", "$950" (short, so a range fits).
    static String money(long v) {
        return "$" + PetPrices.format(v);
    }

    static String range(long low, long high) {
        return high > low ? money(low) + "–" + PetPrices.format(high) : money(low);
    }

    /// The trade menu is showing in FOE+'s wood look.
    public static boolean wood(net.minecraft.client.gui.screens.Screen screen) {
        return screen instanceof AbstractContainerScreen<?> && Configs.mainConfig.enableMod.get()
                && Configs.inventoryScreenConfig.woodTradeScreen.get() && partner(screen.getTitle().getString()) != null;
    }

    // the wood look (the same as FOE+'s quests board)
    static final int EDGE = 0xFF160E09, RIM = 0xFF5A3E2B, BODY = 0xFF3A281D, INNER = 0xFF2A1C14, BAND = 0xFF22160E,
            BAND_LIGHT = 0xFF4A3324, WELL = 0xFF2A1C14, WELL_DARK = 0xFF120B07, WELL_LIP = 0xFF4A3324,
            PAPER = 0xFFEAD9B2, PAPER_HI = 0xFFF7EBCF, PAPER_LO = 0xFFCBB58A, INK = 0xFF2B1D12;

    /// The wood frame, the heading ("You ⇄ InfernalShadow") and a well for every slot, under the menu's items.
    public static void drawBackground(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
        if (!wood(screen)) return;
        String partner = partner(screen.getTitle().getString());
        var pos = (dannypx.foe.mixin.accessor.ContainerScreenPosAccessor) screen;
        int x = pos.foe$leftPos(), y = pos.foe$topPos(), w = pos.foe$imageWidth(), h = pos.foe$imageHeight();
        // under FOE+'s trade screen only your inventory's part shows: its frame starts below the screen
        boolean panel = TradeScreen.instance().active(screen);
        if (panel) {
            int cut = screen.getMenu().slots.size() > 54 ? 6 * 18 + 27 : 0;
            h -= cut;
            y += cut;
        }
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, EDGE);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, RIM);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, BODY);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, INNER);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, BODY);
        if (panel) {
            for (Slot slot : screen.getMenu().slots) {
                if (!(slot.container instanceof Inventory)) continue;
                int sx = pos.foe$leftPos() + slot.x - 1, sy = pos.foe$topPos() + slot.y - 1;
                g.fill(sx, sy, sx + 18, sy + 18, EDGE);
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, WELL);
                g.fill(sx + 1, sy + 1, sx + 17, sy + 2, WELL_DARK);
                g.fill(sx + 1, sy + 1, sx + 2, sy + 17, WELL_DARK);
                g.fill(sx + 1, sy + 16, sx + 17, sy + 17, WELL_LIP);
                g.fill(sx + 16, sy + 1, sx + 17, sy + 17, WELL_LIP);
            }
            return;
        }
        // the heading band
        g.fill(x + 4, y + 3, x + w - 4, y + 15, EDGE);
        g.fill(x + 5, y + 4, x + w - 5, y + 14, BAND);
        g.fill(x + 5, y + 4, x + w - 5, y + 5, BAND_LIGHT);
        Font font = Minecraft.getInstance().font;
        Component head = Component.literal("You").withColor(0xF3E6CF)
                .append(Component.literal("  ⇄  ").withColor(0xA8957A))
                .append(Component.literal(font.plainSubstrByWidth(partner, w - 70)).withColor(0xE8B96A));
        g.text(font, head, x + (w - font.width(head)) / 2, y + 5, 0xFFFFFFFF, false);
        // a well under every slot; the middle column (the trade's own buttons) a plain dark strip
        for (Slot slot : screen.getMenu().slots) {
            int sx = x + slot.x - 1, sy = y + slot.y - 1;
            boolean middle = !(slot.container instanceof Inventory) && slot.getContainerSlot() % 9 == 4;
            g.fill(sx, sy, sx + 18, sy + 18, middle ? WELL_DARK : EDGE);
            if (middle) continue;
            g.fill(sx + 1, sy + 1, sx + 17, sy + 17, WELL);
            g.fill(sx + 1, sy + 1, sx + 17, sy + 2, WELL_DARK);
            g.fill(sx + 1, sy + 1, sx + 2, sy + 17, WELL_DARK);
            g.fill(sx + 1, sy + 16, sx + 17, sy + 17, WELL_LIP);
            g.fill(sx + 16, sy + 1, sx + 17, sy + 17, WELL_LIP);
        }
    }

    public static void render(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
        if (!Configs.inventoryScreenConfig.showTradeValue.get()) return;
        String partner = partner(screen.getTitle().getString());
        if (partner == null) return;
        Side[] s = read(screen);
        var pos = (dannypx.foe.mixin.accessor.ContainerScreenPosAccessor) screen;
        int left = pos.foe$leftPos(), right = left + pos.foe$imageWidth(), top = pos.foe$topPos();
        boolean wood = wood(screen);
        // FOE+'s trade screen has the tags built in
        if (TradeScreen.instance().active(screen)) return;
        int gap = wood ? 7 : 4;
        draw(g, Math.max(2, left - gap - W), top, wood ? "YOU GIVE" : "You give", s[0], null, wood);
        draw(g, right + gap, top, wood ? "THEY GIVE" : partner + " gives", s[1], s[0], wood);
        if (wood && !(s[0].empty() && s[1].empty())) verdict(g, s[1], s[0], (left + right) / 2, top + pos.foe$imageHeight() + 7);
    }

    /// A side's parchment price tag at (x, y), for FOE+'s trade screen.
    static void drawTag(GuiGraphicsExtractor g, int x, int y, int width, String title, Side side) {
        draw(g, x, y, width, title, side, null, true);
    }

    /// How tall a side's tag is.
    static int tagHeight(Side side) {
        int rows = 0;
        if (side.fishCount > 0) rows++;
        if (side.baitCount > 0) rows++;
        if (side.petCount > 0) rows++;
        if (side.itemCount > 0) rows++;
        if (side.money > 0) rows++;
        if (side.other > 0) rows++;
        return 18 + Math.max(1, rows) * ROW + 6 + 13 + 3;
    }

    static void verdictAt(GuiGraphicsExtractor g, Side theirs, Side yours, int cx, int y) {
        verdict(g, theirs, yours, cx, y);
    }

    /// The wood look's verdict, on a parchment tag under the menu: what you come out with.
    private static void verdict(GuiGraphicsExtractor g, Side theirs, Side yours, int cx, int y) {
        Font font = Minecraft.getInstance().font;
        long mid = (theirs.low() + theirs.high()) / 2 - (yours.low() + yours.high()) / 2;
        Component text = mid == 0 ? Component.literal("Even trade").withColor(0x5A4632)
                : Component.literal(mid > 0 ? "You gain about " : "You lose about ").withColor(INK & 0xFFFFFF)
                        .append(Component.literal(money(Math.abs(mid))).withStyle(st -> st.withColor(mid > 0 ? 0x2E7D1E : 0xB3261E).withBold(true)));
        int w = font.width(text) + 20, x = cx - w / 2;
        paper(g, x, y, w, 16);
        g.text(font, text, x + 10, y + 4, 0xFFFFFFFF, false);
    }

    private static void paper(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF2A1C14);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PAPER);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, PAPER_HI);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, PAPER_LO);
    }

    private static void draw(GuiGraphicsExtractor g, int x, int top, String title, Side side, Side yours, boolean wood) {
        draw(g, x, top, W, title, side, yours, wood);
    }

    private static void draw(GuiGraphicsExtractor g, int x, int top, int W, String title, Side side, Side yours, boolean wood) {
        Font font = Minecraft.getInstance().font;
        List<Component[]> rows = new ArrayList<>();
        if (side.fishCount > 0) rows.add(row("Fish", money(Math.round(side.fish)), "×" + side.fishCount));
        if (side.baitCount > 0) rows.add(row("Bait", money(side.bait), "×" + PetPrices.format(side.baitCount)));
        if (side.petCount > 0) rows.add(row("Pets", range(side.petLow, side.petHigh), "×" + side.petCount));
        if (side.itemCount > 0) rows.add(row("Items", money(side.items), "×" + PetPrices.format(side.itemCount)));
        if (side.money > 0) rows.add(row("Money", money(side.money), ""));
        if (side.other > 0) rows.add(row("Other", "—", "×" + side.other));
        boolean compare = !wood && yours != null && !(side.empty() && yours.empty());
        // one clean line each, all at full size: what, how many (grey), what it's worth (gold, on the right)
        int h = 18 + Math.max(1, rows.size()) * ROW + 6 + 13 + (compare ? 12 : 0) + 3;
        int label, count, value, total, line;
        if (wood) {
            // a parchment tag, dark ink
            paper(g, x, top, W, h);
            label = INK; count = 0xFF7A6648; value = 0xFF8A5A00; total = 0xFF2E7D1E; line = 0xFFB49C6F;
            g.text(font, title, x + 6, top + 6, 0xFF7A3E12, false);
        } else {
            g.fill(x + 1, top + 1, x + W - 1, top + h - 1, 0xC0101418);
            g.fill(x + 1, top, x + W - 1, top + 1, 0xFF5A6770);
            g.fill(x + 1, top + h - 1, x + W - 1, top + h, 0xFF5A6770);
            g.fill(x, top + 1, x + 1, top + h - 1, 0xFF5A6770);
            g.fill(x + W - 1, top + 1, x + W, top + h - 1, 0xFF5A6770);
            label = 0xFFAAAAAA; count = 0xFF555555; value = 0xFFFFAA00; total = 0xFF55FF55; line = 0x40FFFFFF;
            Component head = Component.literal(font.plainSubstrByWidth(title, W - 10)).withStyle(ChatFormatting.BOLD);
            g.text(font, head, x + W / 2 - font.width(head) / 2, top + 5, 0xFFFFFFFF, true);
        }
        boolean shadow = !wood;
        int y = top + 18;
        if (rows.isEmpty()) {
            g.text(font, "Nothing yet", x + 6, y, wood ? 0xFF7A6648 : 0xFF555555, shadow);
            y += ROW;
        }
        for (Component[] r : rows) {
            g.text(font, r[0].getString(), x + 6, y, label, shadow);
            if (!r[2].getString().isEmpty()) g.text(font, r[2].getString(), x + 6 + font.width(r[0]) + 4, y, count, shadow);
            g.text(font, r[1].getString(), x + W - 6 - font.width(r[1]), y, value, shadow);
            y += ROW;
        }
        y += 3;
        if (wood) for (int dx = 6; dx < W - 6; dx += 4) g.fill(x + dx, y - 2, x + dx + 2, y - 1, line);
        else g.fill(x + 5, y - 2, x + W - 5, y - 1, line);
        Component sum = Component.literal(range(side.low(), side.high()) + (side.other > 0 ? "+" : "")).withStyle(ChatFormatting.BOLD);
        g.text(font, "Total", x + 6, y + 2, wood ? INK : 0xFFFFFFFF, shadow);
        g.text(font, sum, x + W - 6 - font.width(sum), y + 2, total, shadow);
        if (compare) {
            // what you come out with: their side less yours (pets at the middle of their range)
            long mid = (side.low() + side.high()) / 2 - (yours.low() + yours.high()) / 2;
            Component diff = mid == 0 ? Component.literal("Even trade").withStyle(ChatFormatting.GRAY)
                    : Component.literal((mid > 0 ? "You gain " : "You lose ") + money(Math.abs(mid))).withStyle(mid > 0 ? ChatFormatting.GREEN : ChatFormatting.RED);
            g.text(font, diff, x + (W - font.width(diff)) / 2, y + 14, 0xFFFFFFFF, true);
        }
    }

    private static Component[] row(String name, String value, String count) {
        return new Component[]{Component.literal(name).withStyle(ChatFormatting.GRAY),
                Component.literal(value).withStyle(ChatFormatting.GOLD),
                Component.literal(count).withStyle(ChatFormatting.DARK_GRAY)};
    }
}
