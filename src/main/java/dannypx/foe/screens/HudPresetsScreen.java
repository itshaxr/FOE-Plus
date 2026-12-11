package dannypx.foe.screens;

import dannypx.foe.handler.store.HudPresets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * O → HUD Presets: save your HUD layout under a name, and put any saved one back with a click. Each preset has Load,
 * Overwrite (with your layout now), Rename and Delete. The "Next HUD preset" key (Keybinds; none until you pick one)
 * goes through them in order.
 */
public class HudPresetsScreen extends Screen {
    private final Screen parent;
    private EditBox name;
    /// Renaming this preset (the box holds its new name), or null.
    private String renaming;
    /// Delete pressed once on this preset (pressed again: gone).
    private String deleting;
    private int page;
    private String note = "";
    private int noteColour = 0xFFAAAAAA;
    private static final int ROW = 24, W = 340;

    public HudPresetsScreen(Screen parent) {
        super(Component.literal("HUD Presets"));
        this.parent = parent;
    }

    private int left() { return (width - W) / 2; }
    private int top() { return 54; }

    private int rowsFit() {
        return Math.max(2, (height - top() - 40 - 70) / ROW);
    }

    @Override
    protected void init() {
        String kept = name == null ? "" : name.getValue();
        int l = left(), t = top();
        name = new EditBox(font, l, t, W - 112, 20, Component.literal("Preset name"));
        name.setMaxLength(32);
        name.setHint(Component.literal(renaming != null ? "New name for " + renaming : "Name, e.g. Fishing").withStyle(ChatFormatting.DARK_GRAY));
        name.setValue(kept);
        addRenderableWidget(name);
        if (renaming != null) {
            addRenderableWidget(Button.builder(Component.literal("Rename"), b -> {
                String to = name.getValue().trim();
                if (to.isEmpty()) return;
                if (HudPresets.names().contains(to)) { say("There's already one called " + to, 0xFFFF5555); return; }
                HudPresets.rename(renaming, to);
                say("Renamed to " + to, 0xFF55FF55);
                renaming = null;
                name.setValue("");
                rebuildWidgets();
            }).bounds(l + W - 108, t, 52, 20).build());
            addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> { renaming = null; name.setValue(""); rebuildWidgets(); })
                    .bounds(l + W - 52, t, 52, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("Save current"), b -> {
                String n = name.getValue().trim();
                if (n.isEmpty()) { say("Type a name for it first", 0xFFFFFF55); return; }
                boolean had = HudPresets.names().contains(n);
                HudPresets.saveAs(n);
                say((had ? "Overwrote " : "Saved ") + n, 0xFF55FF55);
                name.setValue("");
                rebuildWidgets();
            }).tooltip(Tooltip.create(Component.literal("Your HUDs as they are now: where each sits, which are on, their sizes and which are combined")))
                    .bounds(l + W - 108, t, 108, 20).build());
        }

        List<String> all = HudPresets.names();
        int per = rowsFit(), pages = Math.max(1, (all.size() + per - 1) / per);
        page = Math.max(0, Math.min(page, pages - 1));
        int y = t + 30;
        for (int i = page * per; i < Math.min(all.size(), (page + 1) * per); i++) {
            String p = all.get(i);
            int bx = l + W;
            bx -= 50;
            addRenderableWidget(Button.builder(Component.literal(p.equals(deleting) ? "Sure?" : "Delete").withStyle(p.equals(deleting) ? ChatFormatting.RED : ChatFormatting.RESET), b -> {
                if (p.equals(deleting)) {
                    HudPresets.delete(p);
                    say("Deleted " + p, 0xFFAAAAAA);
                    deleting = null;
                } else deleting = p;
                rebuildWidgets();
            }).bounds(bx, y, 50, 20).build());
            bx -= 54;
            addRenderableWidget(Button.builder(Component.literal("Rename"), b -> {
                renaming = p;
                deleting = null;
                name.setValue(p);
                rebuildWidgets();
            }).bounds(bx, y, 52, 20).build());
            bx -= 66;
            addRenderableWidget(Button.builder(Component.literal("Overwrite"), b -> {
                HudPresets.saveAs(p);
                say("Saved your HUDs now as " + p, 0xFF55FF55);
                deleting = null;
                rebuildWidgets();
            }).tooltip(Tooltip.create(Component.literal("Replace " + p + " with your HUDs as they are now"))).bounds(bx, y, 64, 20).build());
            bx -= 46;
            addRenderableWidget(Button.builder(Component.literal("Load").withStyle(ChatFormatting.GREEN), b -> {
                if (HudPresets.load(p)) say("Put in " + p, 0xFF55FF55);
                deleting = null;
                rebuildWidgets();
            }).bounds(bx, y, 44, 20).build());
            y += ROW;
        }
        if (pages > 1) {
            int last = pages - 1;
            addRenderableWidget(Button.builder(Component.literal("◀"), b -> { page = page == 0 ? last : page - 1; rebuildWidgets(); })
                    .bounds(l, height - 34, 24, 20).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), b -> { page = page == last ? 0 : page + 1; rebuildWidgets(); })
                    .bounds(l + 28, height - 34, 24, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(l + W - 100, height - 34, 100, 20).build());
    }

    private void say(String text, int colour) {
        note = text;
        noteColour = colour;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        int l = left(), t = top();
        g.drawCenteredString(font, Component.literal("ʜᴜᴅ ᴘʀᴇsᴇᴛs").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), width / 2, 18, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.literal("Save where your HUDs are, which are on and how big, and switch with a click").withStyle(ChatFormatting.GRAY),
                width / 2, 32, 0xFFFFFFFF);
        List<String> all = HudPresets.names();
        String cur = HudPresets.current();
        int per = rowsFit(), y = t + 30;
        if (all.isEmpty()) {
            g.drawString(font, Component.literal("No presets yet: type a name and press Save current").withStyle(ChatFormatting.DARK_GRAY), l, y + 6, 0xFFFFFFFF, false);
        }
        for (int i = page * per; i < Math.min(all.size(), (page + 1) * per); i++) {
            String p = all.get(i);
            boolean on = p.equals(cur);
            int nameRoom = W - 50 - 54 - 66 - 46 - 8;
            String shown = font.plainSubstrByWidth(p, nameRoom - (on ? font.width(" ✔") : 0));
            g.drawString(font, Component.literal(shown).withStyle(on ? ChatFormatting.GOLD : ChatFormatting.WHITE), l, y + 6, 0xFFFFFFFF, true);
            if (on) g.drawString(font, Component.literal(" ✔").withStyle(ChatFormatting.GREEN), l + font.width(shown), y + 6, 0xFFFFFFFF, true);
            y += ROW;
        }
        if (!note.isEmpty()) g.drawCenteredString(font, note, width / 2, height - 48, noteColour);
        String key = dannypx.foe.helper.KeyBindHelper.getTranslatableKey(dannypx.foe.config.Configs.keyBindConfig.nextHudPresetKeybind);
        g.drawString(font, Component.literal("Next HUD preset key: ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(key.equals("Not Bound") ? "not set (Keybinds)" : key).withStyle(ChatFormatting.GRAY)), l + 60, height - 28, 0xFFFFFFFF, false);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
