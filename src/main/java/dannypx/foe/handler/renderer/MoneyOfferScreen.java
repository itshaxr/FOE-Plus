package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerInput;

import java.util.Locale;

/**
 * The trade's money box: clicking your money in a trade opens the server's anvil ("Your offer:"), where the amount
 * is typed as the item's name and taken by clicking the result. FOE+ puts a small wood box over it, in the trade
 * screen's look: the amount (25k, 1.5m and 25,000 all work), quick +1K / +10K / +100K / +1M, Clear, and Cancel /
 * Offer (or Enter). The typing is still the anvil's own name box, moved into FOE+'s box; Offer sends the amount as
 * plain digits and takes the result as the server's menu would.
 */
public final class MoneyOfferScreen {
    private static final MoneyOfferScreen INSTANCE = new MoneyOfferScreen();

    public static MoneyOfferScreen instance() {
        return INSTANCE;
    }

    private MoneyOfferScreen() {}

    /// The trade's money anvil, with the wood trade screen on.
    public static boolean is(Screen screen) {
        if (!(screen instanceof AnvilScreen)) return false;
        if (!Configs.mainConfig.enableMod.get() || !Configs.inventoryScreenConfig.woodTradeScreen.get()) return false;
        return screen.getTitle().getString().trim().toLowerCase(Locale.ROOT).startsWith("your offer");
    }

    //region Where things are (GUI pixels)
    static final int W = 224, H = 94, PAD = 6, HEAD = 13, FIELD_H = 16, CHIP_H = 13, BTN_H = 15;
    static final String[] CHIPS = {"+1", "+1K", "+10K", "+100K", "+1M", "Clear"};
    static final long[] ADDS = {1, 1_000, 10_000, 100_000, 1_000_000, 0};

    static int[] panelAt(Screen s) {
        return new int[]{(s.width - W) / 2, (s.height - H) / 2, W, H};
    }

    static int[] fieldAt(int[] p) {
        return new int[]{p[0] + PAD, p[1] + PAD + HEAD + 5, p[2] - 2 * PAD, FIELD_H};
    }

    static int[] chipAt(int[] p, int i) {
        int y = fieldAt(p)[1] + FIELD_H + 13;
        int w = (p[2] - 2 * PAD - (CHIPS.length - 1) * 3) / CHIPS.length;
        return new int[]{p[0] + PAD + i * (w + 3), y, w, CHIP_H};
    }

    /// {Cancel, Offer}.
    static int[][] buttons(int[] p) {
        int y = p[1] + p[3] - PAD - BTN_H;
        int w = (p[2] - 2 * PAD - 4) / 2;
        return new int[][]{{p[0] + PAD, y, w, BTN_H}, {p[0] + PAD + w + 4, y, w, BTN_H}};
    }

    private static boolean in(double mx, double my, int[] r) {
        return mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3];
    }
    //endregion

    //region The amount
    /// "25k" → 25000, "1.5m" → 1500000, "25,000" → 25000; -1 for something that isn't an amount.
    static long parse(String text) {
        return dannypx.foe.handler.store.PetPrices.parse(text == null ? "" : text);
    }

    private static String full(long v) {
        return String.format(Locale.ROOT, "$%,d", v);
    }
    //endregion

    //region The anvil's name box, moved into FOE+'s box
    private EditBox nameBox(Screen s) {
        return ((dannypx.foe.mixin.accessor.AnvilScreenAccessor) s).foe$name();
    }

    /// Set up when the anvil opens: its name box goes into FOE+'s field, takes only an amount, and starts empty.
    public void init(Screen s) {
        if (!is(s)) return;
        EditBox box = nameBox(s);
        if (box == null) return;
        int[] f = fieldAt(panelAt(s));
        box.setX(f[0] + 14);
        box.setY(f[1] + 4);
        box.setWidth(f[2] - 18);
        box.setTextColor(0xFFFFF4D6);
        box.setMaxLength(16);
        dannypx.foe.compat.Edit.filter(box, t -> t.matches("[0-9kKmMbB.,$ ]*"));
        box.setHint(net.minecraft.network.chat.Component.literal("25k, 1.5m, 25000").withColor(0x8A7A5E));
        String now = box.getValue();
        if (parse(now) <= 0) box.setValue("");
        s.setFocused(box);
        box.setFocused(true);
        pending = false;
        error = null;
        typed = false;
        lastValue = box.getValue();
        lastChange = System.currentTimeMillis();
    }

    private boolean pending, typed;
    private long pendingSince, lastChange;
    private String lastValue = "", error;

    private void setAmount(Screen s, long v) {
        EditBox box = nameBox(s);
        box.setValue(v <= 0 ? "" : Long.toString(v));
        box.moveCursorToEnd(false);
    }

    /// Offer: the amount as plain digits, then the result taken once the server has made it.
    private void offer(Screen s) {
        long v = parse(nameBox(s).getValue());
        if (v <= 0) { error = "Type an amount first"; return; }
        error = null;
        setAmount(s, v);
        pending = true;
        pendingSince = System.currentTimeMillis();
    }

    private void tryTake(Screen s) {
        if (!pending) return;
        long now = System.currentTimeMillis();
        var menu = ((AnvilScreen) s).getMenu();
        Minecraft mc = Minecraft.getInstance();
        // a moment after the last change, so the result is for this amount
        if (now - lastChange >= 300 && menu.getSlot(2).hasItem() && mc.gameMode != null && mc.player != null) {
            pending = false;
            mc.gameMode.handleContainerInput(menu.containerId, 2, 0, ContainerInput.PICKUP, mc.player);
        } else if (now - pendingSince > 3_000) {
            pending = false;
            error = "The server didn't take that amount";
        }
    }
    //endregion

    //region Drawing
    public void render(Screen s, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (!is(s)) return;
        EditBox box = nameBox(s);
        if (box == null) return;
        // the server's paper comes in named "0" a moment after the anvil opens: an empty box until you type
        if (!typed && parse(box.getValue()) <= 0 && !box.getValue().isEmpty()) box.setValue("");
        if (!box.getValue().equals(lastValue)) {
            lastValue = box.getValue();
            lastChange = System.currentTimeMillis();
            error = null;
            if (!lastValue.isEmpty()) typed = true;
        }
        tryTake(s);
        draw(g, s, box, mouseX, mouseY, delta);
    }

    /// The box over the whole screen, with the name box `box` in its field.
    void draw(GuiGraphicsExtractor g, Screen s, EditBox box, int mouseX, int mouseY, float delta) {
        Font font = Minecraft.getInstance().font;
        int[] p = panelAt(s);
        int x = p[0], y = p[1], w = p[2], h = p[3];
        g.nextStratum();
        g.fill(0, 0, s.width, s.height, 0xFF0A0705);   // the anvil under it stays out of sight (none of it shows through)
        // the frame, as the trade screen's
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, TradeValueBox.EDGE);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, TradeValueBox.RIM);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, TradeValueBox.BODY);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, TradeValueBox.INNER);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, TradeValueBox.BODY);
        // the heading
        int hx = x + PAD, hy = y + PAD, hw = w - 2 * PAD;
        g.fill(hx, hy, hx + hw, hy + HEAD, TradeValueBox.EDGE);
        g.fill(hx + 1, hy + 1, hx + hw - 1, hy + HEAD - 1, TradeValueBox.BAND);
        g.fill(hx + 1, hy + 1, hx + hw - 1, hy + 2, TradeValueBox.BAND_LIGHT);
        net.minecraft.network.chat.Component head = net.minecraft.network.chat.Component.literal("OFFER MONEY").withStyle(st -> st.withBold(true));
        g.text(font, head, hx + (hw - font.width(head)) / 2, hy + 3, 0xFFFFE08A, false);

        // the field: a dark well with a gold $ and the anvil's own box in it
        int[] f = fieldAt(p);
        g.fill(f[0], f[1], f[0] + f[2], f[1] + f[3], box.isFocused() ? 0xFFE0A630 : TradeValueBox.EDGE);
        g.fill(f[0] + 1, f[1] + 1, f[0] + f[2] - 1, f[1] + f[3] - 1, 0xFF1E140E);
        g.fill(f[0] + 1, f[1] + 1, f[0] + f[2] - 1, f[1] + 2, 0xFF120B07);
        g.text(font, "$", f[0] + 5, f[1] + 4, 0xFFE0A630, false);
        box.extractRenderState(g, mouseX, mouseY, delta);

        // under it: the amount in full, or what's wrong
        long v = parse(box.getValue());
        String under = error != null ? error : pending ? "Offering " + full(v) + "…" : v > 0 ? "= " + full(v) : "Type an amount, or use the buttons";
        int uc = error != null ? 0xFFE06A5E : v > 0 ? 0xFF8CF07A : 0xFFA8957A;
        g.text(font, under, f[0] + 1, f[1] + FIELD_H + 3, uc, false);

        // the quick buttons
        for (int i = 0; i < CHIPS.length; i++) {
            int[] c = chipAt(p, i);
            boolean over = in(mouseX, mouseY, c);
            boolean clear = ADDS[i] == 0;
            button(g, font, c, CHIPS[i], over, clear ? 0xFF3A2A1E : 0xFF3A2A12, clear ? 0xFF6B4A33 : 0xFF8A6A2A, 0xFFFFE08A);
        }
        // Cancel and Offer
        int[][] b = buttons(p);
        button(g, font, b[0], "Cancel", in(mouseX, mouseY, b[0]), 0xFF5A1A16, 0xFFB0332C, 0xFFFFD6D0);
        button(g, font, b[1], "Offer ✔", in(mouseX, mouseY, b[1]), 0xFF2E6B22, 0xFF8CF07A, 0xFFFFFFFF);
    }

    private static void button(GuiGraphicsExtractor g, Font font, int[] r, String label, boolean over, int body, int edge, int text) {
        if (over) body = lighter(body);
        g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], edge);
        g.fill(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + r[3] - 1, body);
        g.fill(r[0] + 1, r[1] + 1, r[0] + r[2] - 1, r[1] + 2, lighter(body));
        String shown = font.plainSubstrByWidth(label, r[2] - 2);
        // centred on the button's face (inside its 1-pixel edge): the letters are 7 pixels tall, and the font counts
        // one pixel of space after the last one
        g.text(font, shown, r[0] + (r[2] - (font.width(shown) - 1)) / 2, r[1] + 1 + (r[3] - 2 - 7) / 2, text, false);
    }

    private static int lighter(int argb) {
        int rr = Math.min(255, (argb >> 16 & 255) + 30), gg = Math.min(255, (argb >> 8 & 255) + 30), bb = Math.min(255, (argb & 255) + 30);
        return 0xFF000000 | rr << 16 | gg << 8 | bb;
    }
    //endregion

    //region Clicks and keys
    /// The whole screen is FOE+'s box while it's up: clicks on it are its own, the anvil under it gets none.
    public boolean allowClick(Screen s, MouseButtonEvent event) {
        if (!is(s)) return true;
        double x = event.x(), y = event.y();
        int[] p = panelAt(s);
        EditBox box = nameBox(s);
        if (in(x, y, fieldAt(p))) { s.setFocused(box); box.setFocused(true); box.mouseClicked(event, false); return false; }
        for (int i = 0; i < CHIPS.length; i++) {
            if (!in(x, y, chipAt(p, i))) continue;
            click();
            long now = Math.max(0, parse(box.getValue()));
            setAmount(s, ADDS[i] == 0 ? 0 : now + ADDS[i]);
            s.setFocused(box);
            box.setFocused(true);
            return false;
        }
        int[][] b = buttons(p);
        if (in(x, y, b[0])) { click(); s.onClose(); return false; }
        if (in(x, y, b[1])) { click(); offer(s); return false; }
        return false;
    }

    public boolean allowOther(Screen s) {
        return !is(s);
    }

    /// Enter offers.
    public boolean allowKey(Screen s, KeyEvent event) {
        if (!is(s)) return true;
        if (event.key() == dannypx.foe.compat.GLFW.GLFW_KEY_ENTER || event.key() == dannypx.foe.compat.GLFW.GLFW_KEY_KP_ENTER) {
            offer(s);
            return false;
        }
        return true;
    }

    /// The anvil's slots under the box show no tooltip.
    public boolean covers(Screen s) {
        return is(s);
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }
    //endregion
}
