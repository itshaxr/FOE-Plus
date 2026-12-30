package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.InventoryHandler;
import dannypx.foe.handler.store.PetPrices;
import dannypx.foe.helper.FishRarity;
import dannypx.foe.item.PetTagObject;
import dannypx.foe.screens.element.hud.PetPanelElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import dannypx.foe.compat.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Pet Prices page (O → Money → Pet Prices, or U): on the left what a pet is worth, yours to start with,
 * or any you put together (its rating, its rarity, Max Luck, Max Scale); on the right your prices, ten ratings at a
 * time: a Common's to type (one price, or a range: 850K-900K) and every other rarity's worked out from it, with what
 * each rarity is times and what Max Luck and Max Scale add. A Perfect pet (100%: both of them) has neither added: its
 * price is its price. A narrow window has one at a time: the prices, then the pet.
 */
final class PetPage implements MenuPage {
    private static final int SEC = 0xFFF5B82E, SEC_DARK = 0xFF5C3F0C, PANEL = 0xFF101F32, LINE = 0xFF1D3650, CARD = 0xFF14283F, CARD_EDGE = 0xFF23425F, WELL = 0xFF0A1624,
            FIELD_EDGE = 0xFF2D4C6A, SAY = 0xFF8EA6BD, GREEN = 0xFF6BE37A, AMBER = 0xFFFFC857, LUCK = 0xFF55FF55, SCALE = 0xFF4C88F1, PERFECT = 0xFFC77DFF,
            WIDE = 480, PET_W = 156, ROW = 16, POOL = 24;
    /// Each tab's lowest rating (the first goes up to 100%).
    private static final int[] FROM = {90, 80, 70, 60, 50, 40, 30, 0};

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h, footY, footW;
    private final List<EditBox> rowBoxes = new ArrayList<>(), timesBoxes = new ArrayList<>();
    private EditBox luckBox, scaleBox;
    /// The row of the table each price box is for now (-1: not used).
    private final int[] rowOf = new int[POOL];
    private boolean filling = false;
    /// The box being typed in, and what it held before: emptied, or Esc, it's put back.
    private EditBox typing;
    private Runnable before;
    /// The box that had the cursor last frame: a new one has all it holds picked, ready to be typed over.
    private EditBox was;

    /// Your equipped pet (null: none, or one with no price), and what's known of it.
    private PetTagObject pet;
    private String petName = "";
    /// Its 3D model's file (null: none).
    private String petModel;
    private int petRate, petRarity;
    private boolean petLuck, petScale;
    /// What's priced on the left. `mine`: it's your pet as it is.
    private boolean mine = false, luck = false, scale = false;
    private int rate = 80, rarity = 0;

    private int tab = 0, scroll = 0, most = 0;
    /// On a narrow window: the pet is open, over the prices.
    private boolean petOpen = false;
    private boolean sliding = false;
    private int slideX, slideY, slideW = 0;

    @Override public String title() { return "Pet Prices"; }

    @Override public String blurb() { return "Roughly what a pet sells for, by its rating and rarity."; }

    @Override
    public void opened() {
        petOpen = sliding = false;
        readPet();
        if (pet != null) yours();
        else {
            mine = luck = scale = false;
            rate = 80;
            rarity = 0;
            show(rate);
        }
    }

    private void readPet() {
        pet = null;
        try {
            if (!InventoryHandler.instance().hasPet()) return;
            PetTagObject p = InventoryHandler.instance().getCurrentPet();
            petRate = Math.max(0, Math.min(100, (int) Math.round(p.getTotalPercent() * 100.0)));
            petRarity = PetPrices.rarityIndex(PetPanelElement.rarityOf(p));
            if (petRarity < 0 || PetPrices.rowFor(petRate) < 0) return;
            boolean[] max = PetPanelElement.maxedLuckScale(p);
            petLuck = max[0];
            petScale = max[1];
            petName = p.getName().getString().replaceAll("[\\uE000-\\uF8FF]", "").trim().replaceAll("\\s+[Pp]et$", "");
            petModel = dannypx.foe.handler.logic.ServerLooks.pets() ? null : dannypx.foe.helper.Safe.get("pet model", () -> dannypx.foe.handler.renderer.Pet3D.fileOf(p.getItemStack(), petName), null);
            pet = p;
        } catch (RuntimeException ignored) {
            // no pet to read
        }
    }

    /// The left side back on your pet.
    private void yours() {
        mine = true;
        rate = petRate;
        rarity = petRarity;
        luck = petLuck;
        scale = petScale;
        show(rate);
    }

    /// The tab a rating is on.
    private static int tabOf(int to) {
        for (int i = 0; i < FROM.length; i++) if (to >= FROM[i]) return i;
        return FROM.length - 1;
    }

    /// The table's rows on a tab, best first.
    private static List<Integer> on(int tab) {
        List<Integer> out = new ArrayList<>();
        List<PetPrices.Row> rows = PetPrices.rows();
        for (int i = rows.size() - 1; i >= 0; i--) if (tabOf(rows.get(i).to) == tab) out.add(i);
        return out;
    }

    /// The prices opened where this rating is.
    private void show(int rate) {
        int row = PetPrices.rowFor(rate);
        tab = tabOf(row < 0 ? rate : PetPrices.rows().get(row).to);
        scroll = 0;
        int at = on(tab).indexOf(row), see = Math.max(1, rowsSeen());
        if (at >= see) scroll = at - see + 1;
    }

    private void setRate(int to) {
        to = Math.max(0, Math.min(100, to));
        if (to == rate) return;
        // (from a Perfect, which is both, down to one that can't be)
        if (rate == 100) luck = scale = false;
        rate = to;
        mine = false;
        show(to);
    }

    /// Max Luck and Max Scale both is a Perfect: 100%.
    private void both() {
        mine = false;
        if (luck && scale) setRate(100);
    }

    private boolean perfect() { return rate >= 100; }
    private boolean wide() { return w >= WIDE; }

    //region Its text boxes
    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h; this.footY = footY;
        typing = null;
        before = null;
        List<EditBox> out = new ArrayList<>();
        rowBoxes.clear();
        timesBoxes.clear();
        for (int i = 0; i < POOL; i++) {
            int n = i;
            rowOf[i] = -1;
            EditBox[] b = new EditBox[1];
            b[0] = field("Price", 25, "[0-9.,kKmMbB$\\- –]*", t -> {
                if (rowOf[n] < 0 || rowOf[n] >= PetPrices.rows().size()) return;
                PetPrices.Row r = PetPrices.rows().get(rowOf[n]);
                long low = r.low, high = r.high;
                typed(b[0], t, () -> { r.low = low; r.high = high; }, () -> {
                    long[] v = PetPrices.parseRange(t);
                    if (v == null) return;
                    r.low = v[0];
                    r.high = v[1];
                });
            });
            rowBoxes.add(b[0]);
        }
        for (int i = 0; i < PetPrices.RARITIES.length; i++) {
            int n = i;
            EditBox[] b = new EditBox[1];
            b[0] = field("Times", 6, "\\d*", t -> {
                long was = PetPrices.multiplier(n);
                typed(b[0], t, () -> PetPrices.setMultiplier(n, was), () -> {
                    long v = PetPrices.parse(t);
                    if (v > 0) PetPrices.setMultiplier(n, v);
                });
            });
            timesBoxes.add(b[0]);
        }
        luckBox = bonus("Max Luck", PetPrices::maxLuckBonus, PetPrices::setMaxLuckBonus);
        scaleBox = bonus("Max Scale", PetPrices::maxScaleBonus, PetPrices::setMaxScaleBonus);
        out.addAll(rowBoxes);
        out.addAll(timesBoxes);
        out.add(luckBox);
        out.add(scaleBox);
        for (EditBox b : out) b.visible = false;     // (until it's drawn where it goes)
        return out;
    }

    private EditBox bonus(String name, java.util.function.LongSupplier get, java.util.function.LongConsumer set) {
        EditBox[] b = new EditBox[1];
        b[0] = field(name, 13, "[0-9.,kKmMbB$]*", t -> {
            long was = get.getAsLong();
            typed(b[0], t, () -> set.accept(was), () -> {
                long v = PetPrices.parse(t);
                if (v >= 0) set.accept(v);
            });
        });
        return b[0];
    }

    /// Something typed in a box: kept as it's typed (what isn't a number yet changes nothing); emptied, it's as it was.
    private void typed(EditBox b, String text, Runnable back, Runnable set) {
        if (typing != b) {
            typing = b;
            before = back;
        }
        if (text.isBlank()) before.run();
        else set.run();
        PetPrices.save();
    }

    private EditBox field(String label, int longest, String allowed, Consumer<String> typed) {
        EditBox b = new EditBox(font, 0, 0, 40, 10, Component.literal(label));
        b.setBordered(false);
        b.setMaxLength(longest);
        dannypx.foe.compat.Edit.filter(b, t -> t.matches(allowed));
        b.setTextColor(TITLE);
        b.setResponder(t -> { if (!filling) typed.accept(t); });
        return b;
    }

    /// A box with its sign ("$", "x") where it goes now, holding `value` unless it's being typed in.
    private void lay(EditBox b, String sign, int x, int y, int w, int h, String value) {
        b.visible = true;
        int in = 5 + font.width(sign) + 1;
        b.setX(x + in);
        b.setY(y + (h - 8) / 2 + (h % 2 == 0 ? 0 : 1));
        b.setWidth(w - in - 2);
        box(ink.g, x, y, w, h, b.isFocused() ? SEC : FIELD_EDGE, WELL);
        ink.text(sign, x + 5, y + (h - 8) / 2 + (h % 2 == 0 ? 0 : 1), SAY);
        if (b.isFocused() || b.getValue().equals(value)) return;
        filling = true;
        b.setValue(value);
        b.moveCursorToStart(false);     // (a long one seen from its start)
        filling = false;
    }

    private List<EditBox> boxes() {
        List<EditBox> out = new ArrayList<>(rowBoxes);
        out.addAll(timesBoxes);
        out.add(luckBox);
        out.add(scaleBox);
        return out;
    }

    private void unfocus() {
        for (EditBox b : boxes()) b.setFocused(false);
        typing = null;
        before = null;
    }

    /// A number as you'd type it, nothing of it lost: 850000 → "850K", 1234567 → "1234567".
    private static String exact(long v) {
        String s = PetPrices.format(v);
        return PetPrices.parse(s) == v ? s : String.valueOf(v);
    }

    private static String exact(PetPrices.Row r) {
        return exact(r.low) + (r.high > r.low ? "-" + exact(r.high) : "");
    }
    //endregion

    //region Drawing
    @Override
    public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        slideW = 0;
        List<EditBox> all = boxes();
        for (EditBox b : all) b.visible = false;
        // a price being typed: the left side is on it
        for (int i = 0; i < POOL; i++) if (rowBoxes.get(i).isFocused() && rowOf[i] >= 0 && rowOf[i] < PetPrices.rows().size() && rowOf[i] != PetPrices.rowFor(rate)) {
            PetPrices.Row r = PetPrices.rows().get(rowOf[i]);
            if (rate >= 100) luck = scale = false;
            rate = Math.min(100, r.to);
            mine = false;
        }
        if (wide()) {
            petWide(x, y, PET_W, h);
            prices(x + PET_W + PAD, y, w - PET_W - PAD, h);
        } else if (petOpen) petNarrow(x, y, w, h);
        else prices(x, y, w, h);
        for (EditBox b : all) if (!b.visible) b.setFocused(false);
        EditBox now = null;
        for (EditBox b : all) if (b.isFocused()) now = b;
        if (now != null && now != was) {
            now.moveCursorToEnd(false);
            now.setHighlightPos(0);
        }
        was = now;
        if (typing != null && !typing.isFocused()) {
            typing = null;
            before = null;
        }
        foot();
    }

    private void panel(int x, int y, int w, int h) {
        ink.g.fill(x, y, x + w, y + h, PANEL);
        ink.g.fill(x, y, x + w, y + 2, SEC);
    }

    private void petWide(int x, int y, int w, int h) {
        int l = x + 9, r = x + w - 9;
        panel(x, y, w, h);
        ink.g.text(font, StudioScreen.bold(mine ? "Your pet" : "Try a pet"), l, y + 10, TITLE, false);
        if (!mine && pet != null) ink.btn(r - 46, y + 6, 46, 16, "My pet", false, false, true, "Back to the pet you have equipped", this::yours);
        // (closer together in a low window, so what it's worth has its room)
        boolean low = h < 231;
        face(l, y + (low ? 24 : 26), r - l, low ? 34 : 50);
        rating(l, y + (low ? 62 : 85), r - l);
        int cy = rarities(l, y + (low ? 87 : 113), r - l) + (low ? 2 : 5), step = low ? 15 : 17;
        adds(l, r, cy, true);
        adds(l, r, cy + step, false);
        int wy = cy + 2 * step + 1;
        worth(l, wy, r - l, y + h - (low ? 6 : 8) - wy);
    }

    private void petNarrow(int x, int y, int w, int h) {
        panel(x, y, w, h);
        int half = (w - 18 - 8) / 2, l = x + 9, l2 = l + half + 8, r = x + w - 9;
        if (half < 125) {
            // (a very small window: one thing under another, what each adds left to a bigger one)
            ink.btn(r - 44, y + 6, 44, 15, "Prices", false, false, true, "Back to your prices", () -> petOpen = false);
            if (!mine && pet != null) ink.btn(r - 44, y + 23, 44, 15, "My pet", false, false, true, "Back to the pet you have equipped", this::yours);
            face(l, y + 6, r - 48 - l, 32);
            rating(l, y + 41, r - l);
            int cy = rarities(l, y + 65, r - l);
            adds(l, l + half, cy, true);
            adds(l2, r, cy, false);
            worth(l, cy + 16, r - l, Math.min(34, y + h - 3 - cy - 16));
            return;
        }
        face(l, y + 8, half, 40);
        rating(l, y + 53, half);
        rarities(l, y + 78, half);
        int bx = r;
        ink.btn(bx - 44, y + 8, 44, 16, "Prices", false, false, true, "Back to your prices", () -> petOpen = false);
        bx -= 48;
        if (!mine && pet != null) ink.btn(bx - 46, y + 8, 46, 16, "My pet", false, false, true, "Back to the pet you have equipped", this::yours);
        // (what each adds is typed here: there's no room for it under the prices)
        for (int i = 0; i < 2; i++) {
            int cy = y + 29 + i * 18;
            adds(l2, r, cy + 1, i == 0);
            lay(i == 0 ? luckBox : scaleBox, "$", r - 28 - 48, cy, 48, 15, exact(i == 0 ? PetPrices.maxLuckBonus() : PetPrices.maxScaleBonus()));
            if (ink.over(r - 76, cy, 48, 15)) ink.hint = ADDS;
        }
        worth(l2, y + 68, half, h - 68 - 8);
    }

    private static final String ADDS = "What it adds to a Common, times rarity";

    /// Its picture, name and rarity.
    private void face(int x, int y, int w, int h) {
        GuiGraphicsExtractor g = ink.g;
        box(g, x, y, w, h, CARD_EDGE, CARD);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF1F4266, CARD);
        // its 3D model (as big as the box has room for), else its head as the server has it
        int size = Math.min(44, h - 6), px = x + 8, py = y + (h - 32) / 2;
        if (!mine) picture(g, "petprices", px, py, 32);
        else if (!PetStill.draw(g, petModel, x + 4, y + (h - size) / 2, size)) {
            ItemStack s = pet.getItemStack();
            g.pose().pushMatrix();
            g.pose().translate(px, py);
            g.pose().scale(2f, 2f);
            try {
                g.item(s, 0, 0);
            } catch (RuntimeException ignored) {
                // (a picture the pack hasn't)
            }
            g.pose().popMatrix();
        }
        int tx = mine && petModel != null ? x + 4 + size + 6 : px + 41, room = x + w - 4 - tx;
        List<FormattedCharSequence> name = font.split(Component.literal(mine ? petName : "Any pet"), room);
        int lines = Math.min(2, name.size()), ty = y + (h - lines * 10 - 10) / 2 + 1;
        for (int i = 0; i < lines; i++) g.text(font, name.get(i), tx, ty + i * 10, TITLE, false);
        g.text(font, FishRarity.badgeOf(PetPrices.RARITIES[rarity]), tx, ty + lines * 10 + 1, 0xFFFFFFFF, false);
    }

    /// Its rating, to slide.
    private void rating(int x, int y, int w) {
        GuiGraphicsExtractor g = ink.g;
        ink.text("Rating", x, y, SAY);
        Component pc = StudioScreen.bold(rate + "%");
        g.text(font, pc, x + w - font.width(pc), y, TITLE, false);
        if (perfect() && (!mine || petLuck && petScale)) ink.text("Perfect", x + w - font.width(pc) - 5 - font.width("Perfect"), y, PERFECT);
        slideX = x;
        slideY = y + 11;
        slideW = w;
        int at = Math.round(rate / 100f * (w - 6)) + 3;
        boolean o = sliding || ink.over(x, slideY - 2, w, 14);
        if (o) ink.hint = "Drag it, or scroll for one at a time";
        g.fill(x, y + 15, x + w, y + 17, 0xFF34506C);
        g.fill(x, y + 15, x + at, y + 17, SEC);
        box(g, x + at - 3, y + 11, 6, 10, o ? 0xFFFEFEFE : 0xFFFFE3A0, SEC);
    }

    /// The five rarities to pick from, over two rows; returns where they end.
    private int rarities(int x, int y, int w) {
        int[] wide = new int[5];
        for (int i = 0; i < 5; i++) wide[i] = font.width(FishRarity.badgeOf(PetPrices.RARITIES[i]));
        int[][] rows = {{0, 1, 2}, {3, 4}};
        for (int k = 0; k < 2; k++) {
            int need = 0, bx = x;
            for (int i : rows[k]) need += wide[i];
            int spare = w - need - 4 * (rows[k].length - 1);
            for (int n = 0; n < rows[k].length; n++) {
                int i = rows[k][n], bw = n == rows[k].length - 1 ? x + w - bx : wide[i] + spare / rows[k].length;
                boolean on = i == rarity, o = ink.hot(bx, y, bw, 15, null, () -> {
                    if (i == rarity) return;
                    rarity = i;
                    mine = false;
                });
                box(ink.g, bx, y, bw, 15, on ? SEC : o ? 0xFF3E6C94 : TILE_EDGE, on ? SEC_DARK : o ? TILE_HOT : TILE);
                ink.g.text(font, FishRarity.badgeOf(PetPrices.RARITIES[i]), bx + (bw - wide[i] + 1) / 2, y + 3, 0xFFFFFFFF, false);
                bx += bw + 4;
            }
            y += 18;
        }
        return y;
    }

    /// Max Luck, or Max Scale: whether it has it, and what that adds. A Perfect has both, and nothing's added for them.
    private void adds(int l, int r, int y, boolean isLuck) {
        boolean on = perfect() || (isLuck ? luck : scale);
        ink.text(isLuck ? "♣" : "⚓", l, y + 2, isLuck ? LUCK : SCALE);
        ink.text(isLuck ? "Max Luck" : "Max Scale", l + 11, y + 2, on ? TITLE : DIM);
        if (perfect()) {
            if (wide()) ink.right("Included", r, y + 2, SAY);
            if (ink.over(l, y - 1, r - l, 15)) ink.hint = "A Perfect pet's price already has it";
            if (!wide()) ToggleSwitch.draw(ink.g, r - 24, y, 24, 12, true, "petprices:" + isLuck);
            return;
        }
        ink.toggle(r - 24, y, on, "petprices:" + isLuck, "Both of them is a Perfect pet: 100%", () -> {
            if (isLuck) luck = !luck;
            else scale = !scale;
            both();
        });
        if (on && wide()) ink.right("+" + PetPrices.format((isLuck ? PetPrices.maxLuckBonus() : PetPrices.maxScaleBonus()) * PetPrices.multiplier(rarity)), r - 29, y + 2, GREEN);
    }

    private void worth(int x, int y, int w, int h) {
        GuiGraphicsExtractor g = ink.g;
        box(g, x, y, w, h, SEC, SEC_DARK);
        int row = PetPrices.rowFor(rate);
        if (row < 0) {
            ink.centre("No price for it", x + w / 2, y + (h - 8) / 2, 0xFFE8CF98);
            return;
        }
        if (h < 32) {
            ink.g.centeredText(font, StudioScreen.bold("Worth about $" + PetPrices.format(PetPrices.price(row, rarity, luck, scale))), x + w / 2, y + (h - 8) / 2 + 1, AMBER);
            if (ink.over(x, y, w, h)) ink.hint = "Real prices change with events";
            return;
        }
        boolean three = h >= 48;
        int high = three ? 42 : 30, ty = y + (h - high) / 2;
        ink.centre("Worth about", x + w / 2, ty, 0xFFE8CF98);
        Component c = StudioScreen.bold("$" + PetPrices.format(PetPrices.price(row, rarity, luck, scale)));
        float size = font.width(c) * 2 <= w - 8 ? 2f : font.width(c) * 1.5f <= w - 8 ? 1.5f : 1f;
        g.pose().pushMatrix();
        g.pose().translate(x + w / 2f - font.width(c) * size / 2f, ty + 12 + (2f - size) * 4f);
        g.pose().scale(size, size);
        g.text(font, c, 0, 0, AMBER, true);
        g.pose().popMatrix();
        if (three) ink.centre("Only an estimate", x + w / 2, ty + 34, 0xFFBFA36A);
        if (ink.over(x, y, w, h)) ink.hint = "Real prices change with events";
    }

    /// Whether a column has room for its rarity's badge; if not, its box has its color instead.
    private boolean badges(int col) { return col >= font.width(FishRarity.badgeOf("legendary")) + 2; }

    private int[] columns(int room) {
        int first = 0, common = 62;
        boolean ranges = ranges();
        for (int i : on(tab)) {
            PetPrices.Row r = PetPrices.rows().get(i);
            first = Math.max(first, font.width(label(r)));
            common = Math.max(common, font.width("$" + exact(r)) + 20);
        }
        first = Math.max(first + (ranges ? 5 : 8), wide() ? ranges ? 37 : 44 : 30);
        common = Math.min(common, room * 2 / 5) + gap();
        return new int[]{first, common, (room - first - common) / across(room - first - common).length};
    }

    /// The rarities with a column beside Common's: all four, or in a very small window as many as fit, the picked one in them.
    private int[] across(int room) {
        int n = Math.max(1, Math.min(4, room / 34)), from = Math.max(1, Math.min(rarity, 5 - n));
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = from + i;
        return out;
    }

    private int[] across = {1, 2, 3, 4};

    /// Whether a price on this tab is a range (its columns are closer then, so each fits whole).
    private boolean ranges() {
        for (int i : on(tab)) if (PetPrices.rows().get(i).high > PetPrices.rows().get(i).low) return true;
        return false;
    }

    /// The room between two columns.
    private int gap() { return !wide() || ranges() ? 3 : 8; }

    private int headH() { return badges(columns((wide() ? w - PET_W - PAD : w) - 18)[2]) ? 27 : 17; }

    private int rowsSeen() {
        if (font == null) return 11;
        return (h - 30 - headH() - (wide() ? 25 : 5)) / ROW;
    }

    private static String label(PetPrices.Row r) { return r.from == r.to ? r.from + "%" : r.from + "-" + r.to + "%"; }

    /// Your prices: a tab's ratings down, the rarities across.
    private void prices(int x, int y, int w, int h) {
        GuiGraphicsExtractor g = ink.g;
        int l = x + 9, r = x + w - 9;
        panel(x, y, w, h);
        int tabsR = r;
        if (!wide()) {
            ink.btn(r - 32, y + 7, 32, 16, "Pet", false, false, true, "What your pet, or any other, is worth", () -> { petOpen = true; unfocus(); });
            tabsR = r - 36;
        }
        tabs(l, y + 8, tabsR - l);

        int[] cols = columns(r - l);
        across = across(r - l - cols[0] - cols[1]);
        int hy = y + 30, top = hy + headH();
        boolean badges = badges(cols[2]);
        if (badges) {
            ink.text("Rating", l, hy + 1, SAY);
            if (wide()) ink.text("Times", l, hy + 14, SAY);
        }
        for (int k = 0; k <= across.length; k++) {
            int i = k == 0 ? 0 : across[k - 1], cx = l + cols[0] + (k == 0 ? 0 : cols[1] + (k - 1) * cols[2]), by = badges ? hy + 11 : hy;
            if (badges) g.text(font, FishRarity.badgeOf(PetPrices.RARITIES[i]), cx + (wide() ? 5 : 0), hy, 0xFFFFFFFF, false);
            String v = String.valueOf(PetPrices.multiplier(i));
            int bw = Math.min((i == 0 ? cols[1] : cols[2]) - 4, Math.max(32, font.width(v) + 20));
            lay(timesBoxes.get(i), "x", cx, by, bw, 14, v);
            if (!badges) g.fill(cx, by, cx + 3, by + 14, STRIPS[i]);
            if (ink.over(cx, hy, bw, top - hy - 2)) ink.hint = NAMES[i] + ": a Common's price times this";
        }

        List<Integer> show = on(tab);
        int see = Math.max(1, Math.min(POOL, rowsSeen()));
        most = Math.max(0, show.size() - see);
        scroll = Math.max(0, Math.min(scroll, most));
        int end = r - (most > 0 ? 4 : 0), mineRow = PetPrices.rowFor(rate);
        for (int k = 0; k < POOL; k++) {
            int i = k < see && k + scroll < show.size() ? show.get(k + scroll) : -1;
            EditBox b = rowBoxes.get(k);
            if (rowOf[k] != i) {
                b.setFocused(false);
                rowOf[k] = i;
            }
            if (i < 0) continue;
            row(i, b, l, end, top + k * ROW, cols, i == mineRow, k > 0 && rowOf[k - 1] != mineRow);
        }
        if (most > 0) {
            int bh = see * ROW, size = Math.max(12, bh * see / show.size()), at = (bh - size) * scroll / most;
            g.fill(x + w - 5, top, x + w - 2, top + bh, 0xFF071220);
            g.fill(x + w - 5, top + at, x + w - 2, top + at + size, 0xFF34506C);
        }
        if (!wide()) return;

        // what Max Luck and Max Scale add
        int by = y + h - 23, bx = l;
        g.fill(l, by, r, by + 1, LINE);
        for (int i = 0; i < 2; i++) {
            String s = i == 0 ? "Max Luck adds" : "Max Scale adds", v = exact(i == 0 ? PetPrices.maxLuckBonus() : PetPrices.maxScaleBonus());
            ink.text(i == 0 ? "♣" : "⚓", bx, by + 9, i == 0 ? LUCK : SCALE);
            ink.text(s, bx + 11, by + 9, TEXT);
            int fx = bx + 17 + font.width(s), fw = Math.max(50, font.width(v) + 20);
            lay(i == 0 ? luckBox : scaleBox, "$", fx, by + 5, fw, 15, v);
            if (ink.over(bx, by + 4, fx + fw - bx, 17)) ink.hint = "Not on a Perfect (100%) pet";
            bx = fx + fw + 12;
        }
        if (bx + font.width("times rarity") <= r) ink.right("times rarity", r, by + 9, DIM);
    }

    private static final int[] STRIPS = {0xFFE8EEF5, 0xFF2F8FD8, 0xFF23C738, 0xFFF08C14, 0xFFE03A3A};
    private static final String[] NAMES = {"Common", "Rare", "Epic", "Legendary", "Mythical"};

    private void tabs(int x, int y, int w) {
        String[] names = new String[FROM.length];
        int all = 0;
        for (int i = 0; i < names.length; i++) {
            names[i] = FROM[i] + "-" + (i == 0 ? 100 : FROM[i - 1] - 1);
            all += font.width(names[i] + "%");
        }
        boolean percent = all + names.length * 8 <= w;
        if (!percent) all -= names.length * font.width("%");
        // (a very small window: "90+", "80s")
        if (all + names.length * 5 > w + 3) {
            all = 0;
            for (int i = 0; i < names.length; i++) {
                if (i < names.length - 1) names[i] = FROM[i] + (i == 0 ? "+" : "s");
                all += font.width(names[i]);
            }
        }
        // (smaller still: one at a time, an arrow each side)
        if (all + names.length * 5 > w + 3) {
            ink.arrow(x, y, 15, "before", false, tab > 0, null, () -> { tab--; scroll = 0; });
            ink.arrow(x + w - 15, y, 15, "after", false, tab < FROM.length - 1, null, () -> { tab++; scroll = 0; });
            box(ink.g, x + 18, y, w - 36, 15, SEC, SEC_DARK);
            ink.centre(FROM[tab] + "-" + (tab == 0 ? 100 : FROM[tab - 1] - 1) + "%", x + w / 2, y + 4, TITLE);
            return;
        }
        int spare = w + 3 - all, used = 0, tx = x;
        for (int i = 0; i < names.length; i++) {
            int n = i;
            String s = percent ? names[i] + "%" : names[i];
            used += font.width(s);
            int next = x + used + spare * (i + 1) / names.length, tw = next - 3 - tx;
            boolean on = i == tab, o = ink.hot(tx, y, tw, 15, null, () -> { tab = n; scroll = 0; });
            box(ink.g, tx, y, tw, 15, on ? SEC : o ? 0xFF3E6C94 : TILE_EDGE, on ? SEC_DARK : o ? TILE_HOT : TILE);
            ink.centre(s, tx + tw / 2 + 1, y + 4, on ? TITLE : o ? TEXT : DIM);
            tx = next;
        }
    }

    private void row(int i, EditBox b, int l, int r, int y, int[] cols, boolean on, boolean line) {
        GuiGraphicsExtractor g = ink.g;
        PetPrices.Row pr = PetPrices.rows().get(i);
        if (on) {
            g.fill(l - 5, y, r + (most > 0 ? 2 : 5), y + ROW, SEC_DARK);
            g.fill(l - 5, y, l - 3, y + ROW, SEC);
        } else if (line) g.fill(l, y, r, y + 1, LINE);
        ink.text(label(pr), l + (wide() ? 2 : 0), y + 5, on ? TITLE : TEXT);
        int cx = l + cols[0], gap = gap();
        lay(b, "$", cx, y + 2, cols[1] - gap, 13, exact(pr));
        if (ink.over(cx, y, cols[1] - 8, ROW)) ink.hint = "One price, or a range like 800K-850K";
        cx += cols[1];
        for (int k = 0; k < across.length; k++, cx += cols[2]) {
            int c = across[k], n = c, cw = cols[2] - gap;
            long[] p = PetPrices.price(i, c, false, false);
            String v = "$" + PetPrices.format(p);
            boolean cell = on && c == rarity;
            boolean o = ink.hot(cx, y, cw, ROW, null, () -> {
                if (rate >= 100 || pr.to >= 100) luck = scale = false;
                rate = Math.min(100, pr.to);
                rarity = n;
                mine = false;
            });
            if (cell) box(g, cx, y + 1, cw, ROW - 2, AMBER, 0xFF7A5512);
            else if (o) box(g, cx, y + 1, cw, ROW - 2, 0xFF3E6C94, 0xFF1B3450);
            // (a range too long for its column: from its low, the whole of it along the foot)
            if (font.width(v) > cw) {
                if (o) ink.hint = v;
                v = "$" + PetPrices.format(p[0]) + (p[1] > p[0] ? "+" : "");
            }
            int in = Math.min(5, Math.max(1, (cw - font.width(v)) / 2));
            ink.text(v, cx + in, y + 5, cell ? AMBER : on || o ? TITLE : TEXT);
            if (o && ink.hint == null) ink.hint = pr.to >= 100 ? "Perfect: nothing is added to this" : "Click it to see it with Max Luck or Max Scale";
        }
    }

    /// Along the menu's foot: the switch and the reset, left of Done.
    private void foot() {
        int r = x + w - 64 - 6;
        if (wide() || !petOpen) {
            String reset = "Reset all";
            int bw = font.width(reset) + 16, bx = r - bw;
            boolean o = ink.hot(bx, footY, bw, FOOT, "Every price back to how FOE+ starts", () -> ConfirmReset.restore(Minecraft.getInstance().gui.screen(),
                    "the whole pet price table (bands, multipliers and the Max Luck / Max Scale bonuses)", () -> {
                        unfocus();
                        PetPrices.reset();
                    }));
            box(ink.g, bx, footY, bw, FOOT, o ? 0xFFC9555F : 0xFF8E3A42, o ? 0xFF6B2A34 : 0xFF51212A);
            ink.g.centeredText(font, reset, bx + bw / 2, footY + 7, 0xFFFFD6D6);
            r = bx - 12;
        }
        if (wide() || petOpen) {
            // (in a small window, with the pet, in place of the reset)
            var v = Configs.mainConfig.petTooltipPrice;
            String s = "Price in tooltips";
            int sx = r - 24 - 6 - font.width(s);
            boolean o = ink.hot(sx - 3, footY, r - sx + 6, FOOT, "Hover a pet to see its worth", () -> { v.accept(!v.get()); Configs.mainConfig.save(); });
            ink.text(s, sx, footY + 6, o ? 0xFFFFFFFF : TEXT);
            ToggleSwitch.draw(ink.g, r - 24, footY + 4, 24, 12, v.get(), "petprices:tips");
            r = sx - 12;
        }
        footW = r - x;
    }

    @Override
    public Component hint() {
        String s = ink.hint != null ? ink.hint : !wide() && !petOpen ? "Type a Common's price" : wide() ? "Click any price to see it on the left" : "";
        return Component.literal(font.width(s) <= footW ? s : "").withColor(DIM & 0xFFFFFF);
    }

    @Override public int footRoom() { return footW; }
    //endregion

    //region The mouse and the keys
    private void slide(double mx) {
        setRate((int) Math.round((mx - slideX - 3) / Math.max(1, slideW - 6) * 100));
    }

    @Override
    public boolean click(double mx, double my) {
        for (EditBox b : boxes()) if (b.visible && b.isMouseOver(mx, my)) return false;
        // (beside its words, but in the box: still the box)
        unfocus();
        if (slideW > 0 && mx >= slideX - 2 && mx < slideX + slideW + 2 && my >= slideY - 2 && my < slideY + 12) {
            sliding = true;
            slide(mx);
            return true;
        }
        return ink.click(mx, my) || mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean drag(double mx, double my) {
        if (!sliding) return false;
        slide(mx);
        return true;
    }

    @Override
    public boolean letGo(double mx, double my) {
        boolean was = sliding;
        sliding = false;
        return was;
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        if (mx < x || mx >= x + w || my < y || my >= y + h) return false;
        int by = (int) Math.signum(dy);
        if (wide() ? mx < x + PET_W : petOpen) {
            if (slideW > 0 && mx >= slideX && mx < slideX + slideW && my >= slideY - 14 && my < slideY + 14) setRate(rate + by);
            return true;
        }
        scroll -= by;       // (kept within them as they're drawn)
        return true;
    }

    @Override
    public boolean key(KeyEvent e) {
        int key = e.key();
        EditBox on = null;
        for (EditBox b : boxes()) if (b.isFocused()) on = b;
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (on == null) return false;
            unfocus();
            return true;
        }
        if (key != GLFW.GLFW_KEY_ESCAPE) return false;
        if (on != null) {
            // what it was before you typed
            if (typing == on && before != null) {
                before.run();
                PetPrices.save();
            }
            unfocus();
            return true;
        }
        if (!wide() && petOpen) {
            petOpen = false;
            return true;
        }
        return false;
    }
    //endregion
}
