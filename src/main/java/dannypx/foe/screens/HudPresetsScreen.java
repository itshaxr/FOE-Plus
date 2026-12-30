package dannypx.foe.screens;

import dannypx.foe.handler.store.HudPresets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * HUD Presets (from Move HUDs, or O → HUDs): save your HUD layout under a name, and put any saved one back with a click;
 * your HUDs show behind it as they change. Each preset can be put in, written over with your layout now, renamed or
 * deleted. The "Next HUD preset" key (none until you pick one) goes through them in order.
 */
public class HudPresetsScreen extends Screen implements MenuScale.Fits {
    private static final int W = 380, ROW = 22, PAD = 8;

    private final Screen parent;
    private final HudInk ink = new HudInk();
    private EditBox name;
    /// Renaming this preset (the box holds its new name), or null.
    private String renaming;
    /// Delete pressed once on this preset (pressed again: gone).
    private String deleting;
    private int scroll;
    /// What was just done, said over the bar for a moment.
    private Component note;
    private long noteAt;

    public HudPresetsScreen(Screen parent) {
        super(Component.literal("HUD Presets"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        String kept = name == null ? "" : name.getValue();
        name = new EditBox(font, 0, 0, 100, 10, Component.literal("Preset name"));
        name.setBordered(false);
        name.setMaxLength(32);
        name.setTextColor(0xFFFFFFFF);
        name.setValue(kept);
        addRenderableWidget(name);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x59000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ink.begin(g, mouseX, mouseY);
        List<String> all = HudPresets.names();
        int barY = height >= 400 ? height - 64 - HudInk.BAR : height - HudInk.BAR - 5;
        int fits = Math.max(1, (barY - 24 - 26 - 2 * PAD - 28) / ROW), shown = Math.min(fits, all.size());
        scroll = Math.max(0, Math.min(all.size() - fits, scroll));
        int h = 2 * PAD + Math.max(1, shown) * ROW + 26, w = Math.min(W, width - 16);
        int x = (width - w) / 2, top = Math.max(8, 26 + (barY - 50 - h) / 2), right = x + w - PAD;
        HudInk.window(g, x, top, w, h);
        int y = top + PAD;
        if (all.isEmpty()) ink.text("Nothing saved yet. Give your layout a name below", x + PAD + 2, y + 6, HudInk.DIM);
        String cur = HudPresets.current();
        String[] words = {"Use", "Overwrite", "Rename", "Delete"};
        int[] ws = new int[4];
        int aw = -2;
        for (int k = 0; k < 4; k++) aw += (ws[k] = font.width(words[k]) + 12) + 2;
        for (int i = 0; i < shown; i++) {
            String p = all.get(i + scroll);
            boolean sure = p.equals(deleting), on = p.equals(cur);
            int ly = y + i * ROW, bx = right - aw;
            ink.panel(x + PAD, ly, w - 2 * PAD, ROW - 3);
            if (on) g.fill(x + PAD, ly, x + PAD + 2, ly + ROW - 3, 0xFF4FD06A);
            ink.text(ink.fit(p, bx - x - PAD - 14), x + PAD + 8, ly + 6, on ? 0xFF8FF0A8 : HudInk.TITLE);
            String[] tips = {"Put your HUDs where this one has them", "Save your HUDs as they are now in its place", null, sure ? "Click again to delete it" : null};
            Runnable[] run = {() -> use(p), () -> over(p), () -> rename(p), () -> delete(p)};
            for (int k = 0; k < 4; k++) {
                ink.btn(bx, ly + 1, ws[k], ROW - 5, k == 3 && sure ? "Sure?" : words[k], k == 3 && sure, false, true, tips[k], run[k]);
                bx += ws[k] + 2;
            }
        }
        if (all.size() > fits) {
            int high = shown * ROW - 3, part = Math.max(8, high * fits / all.size());
            g.fill(x + w - 5, y + (high - part) * scroll / (all.size() - fits), x + w - 3, y + (high - part) * scroll / (all.size() - fits) + part, 0xFF3E6C94);
        }
        // a name, and what to do with it
        y += Math.max(1, shown) * ROW + 5;
        String go = renaming != null ? "Rename it" : "Save this layout";
        int gw = font.width(go) + 20, cancel = renaming != null ? font.width("Never mind") + 14 + 4 : 0;
        ink.btn(right - gw - cancel, y, gw, 20, go, false, true, true, renaming != null ? null : "Where your HUDs are, which are on, and their sizes", this::go);
        if (renaming != null) ink.btn(right - cancel + 4, y, cancel - 4, 20, "Never mind", false, false, true, null, () -> { renaming = null; name.setValue(""); });
        int nx = x + PAD, nw = right - gw - cancel - 5 - nx;
        HudInk.box(g, nx, y, nw, 20, name.isFocused() ? HudInk.ACCENT : FoeSettingsScreen.EDGE, FoeSettingsScreen.WELL);
        name.setX(nx + 7);
        name.setY(y + 6);
        name.setWidth(nw - 12);
        name.setHint(Component.literal(renaming != null ? "New name for " + renaming : "Name it, like Fishing").withColor(HudInk.DIM));

        ink.bar(List.of(ink.done(barY + HudInk.IN, this::onClose)), width / 2, barY, width);
        Component say = ink.hint != null ? Component.literal(ink.hint) : note != null && net.minecraft.util.Util.getMillis() - noteAt < 3000 ? note : key();
        HudInk.tag(g, say, width / 2, barY - 20, width);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    /// The key that goes through them.
    private static Component key() {
        String key = dannypx.foe.helper.KeyBindHelper.getTranslatableKey(dannypx.foe.config.Configs.keyBindConfig.nextHudPresetKeybind);
        return Component.literal("Key for the next one: ")
                .append(Component.literal(key.equals("Not Bound") ? "not set (Settings, Keys)" : key).withColor(HudInk.TITLE));
    }

    private void say(String text, ChatFormatting colour) {
        note = Component.literal(text).withStyle(colour);
        noteAt = net.minecraft.util.Util.getMillis();
    }

    private void use(String p) {
        if (HudPresets.load(p)) say("Now using " + p, ChatFormatting.GREEN);
        deleting = null;
    }

    private void over(String p) {
        HudPresets.saveAs(p);
        say("Saved your HUDs now as " + p, ChatFormatting.GREEN);
        deleting = null;
    }

    private void rename(String p) {
        renaming = p;
        deleting = null;
        name.setValue(p);
        name.setFocused(true);
        setFocused(name);
    }

    private void delete(String p) {
        if (!p.equals(deleting)) {
            deleting = p;
            return;
        }
        HudPresets.delete(p);
        if (p.equals(renaming)) renaming = null;
        say("Deleted " + p, ChatFormatting.GRAY);
        deleting = null;
    }

    private void go() {
        String n = name.getValue().trim();
        if (n.isEmpty()) {
            say("Type a name for it first", ChatFormatting.YELLOW);
            return;
        }
        boolean had = HudPresets.names().contains(n);
        if (renaming != null) {
            if (had && !n.equals(renaming)) {
                say("There's already one called " + n, ChatFormatting.RED);
                return;
            }
            HudPresets.rename(renaming, n);
            say("Renamed to " + n, ChatFormatting.GREEN);
            renaming = null;
        } else {
            HudPresets.saveAs(n);
            say((had ? "Overwrote " : "Saved ") + n, ChatFormatting.GREEN);
        }
        name.setValue("");
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        if (name.isMouseOver(e.x(), e.y())) return super.mouseClicked(e, twice);
        if (e.button() == 1 && ink.click(e.x(), e.y())) return true;
        name.setFocused(false);
        setFocused(null);
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll -= (int) Math.signum(dy);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (name.isFocused() && (e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_ENTER || e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_KP_ENTER)) {
            go();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
