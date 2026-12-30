package dannypx.foe.screens;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.type.Pet3DStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's 3D Pets page (O → My look → 3D Pets): the three ways the pets that follow players can be drawn, side by
 * side, whose they are, and which pets and skins have a model.
 */
final class Pet3DPage implements MenuPage {
    private static final int SEC = 0xFFF07AD0, SEC_DARK = 0xFF5A2460, PANEL = 0xFF101F32, LINE = 0xFF1D3650, CARD_EDGE = 0xFF23425F, SAY = 0xFF8EA6BD;
    /// The three pictures, side by side.
    private static final Identifier PICTURES = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/pets3d.png");
    private static final int PIC_W = 380, PIC_H = 300;
    private static final String[] WHAT = {"The head the server shows", "The same head, with real ears and a nose", "Body, legs and tail too, and it moves"},
            SHORT = {"The server's head", "Ears and nose", "Hops, trots, swims"};
    /// Which pets and skins have a model: every pet, so only the skins are named (worked out once).
    private static String made = null;

    private static String made() {
        if (made != null) return made;
        List<String> skins = dannypx.foe.handler.renderer.Pet3D.made().stream().filter(dannypx.foe.handler.renderer.Pet3D.Made::skin).map(dannypx.foe.handler.renderer.Pet3D.Made::name).distinct().toList();
        return made = "Every pet has a 3D model" + (skins.isEmpty() ? "" : ", and so do these skins: " + String.join(", ", skins)) + ". A new pet or skin keeps the server's look until it has one too.";
    }

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h;

    @Override public String title() { return "3D Pets"; }

    @Override public String blurb() { return "How the pets that follow players look, on your screen."; }

    @Override public void opened() {}

    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h;
        return List.of();
    }

    @Override
    public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        Pet3DStyle now = Configs.rendererConfig.pets3d.get();
        Pet3DStyle[] all = Pet3DStyle.values();
        // which pets have one, and whose: under the cards
        List<FormattedCharSequence> made = font.split(Component.literal(made()), w - 18);
        List<FormattedCharSequence> from = font.split(Component.literal("FOE+'s own models, made with the help of AI from the look of the server's pets. " + BobberScreen.NOT_THEIRS), w - 18);
        int under = 34 + made.size() * 10 + 8 + from.size() * 10 + 9, cardsH = h - under - PAD, cw = (w - 2 * PAD) / 3;
        for (int i = 0; i < all.length; i++) card(all[i], i, x + i * (cw + PAD), i == 2 ? w - 2 * (cw + PAD) : cw, cardsH, all[i] == now);

        int top = y + h - under;
        g.fill(x, top, x + w, y + h, PANEL);
        g.fill(x, top, x + w, top + 2, SEC);
        boolean mine = Configs.rendererConfig.pets3dMine.get(), off = now == Pet3DStyle.OFF;
        ink.text("Only my pet", x + 9, top + 13, off ? OFF : TITLE);
        int after = x + 9 + font.width("Only my pet") + 10, room = w - 9 - 30 - (after - x);
        String says = off ? "Pick one of the 3D looks first" : mine ? "Everyone else's stays as the server shows it" : "Off: everyone's pets are in 3D";
        if (font.width(says) <= room) ink.text(says, after, top + 13, off ? OFF : SAY);
        ink.toggle(x + w - 9 - 24, top + 11, mine, "pets3d:mine", mine ? "Show everyone's pets in 3D" : "Only show your own pet in 3D", () -> {
            Configs.rendererConfig.pets3dMine.accept(!mine);
            Configs.rendererConfig.save();
        });
        g.fill(x + 9, top + 30, x + w - 9, top + 31, LINE);
        int ly = top + 37;
        for (FormattedCharSequence l : made) {
            g.text(font, l, x + 9, ly, SAY, false);
            ly += 10;
        }
        g.fill(x + 9, ly + 2, x + w - 9, ly + 3, LINE);
        ly += 9;
        for (FormattedCharSequence l : from) {
            g.text(font, l, x + 9, ly, FoeSettingsScreen.SOFT, false);
            ly += 10;
        }
    }

    private void card(Pet3DStyle style, int i, int cx, int cw, int ch, boolean on) {
        GuiGraphicsExtractor g = ink.g;
        boolean o = ink.hot(cx, y, cw, ch, on ? "You're using this one" : (style == Pet3DStyle.OFF ? "Use the server's look" : style == Pet3DStyle.HEAD ? "Use the 3D head" : "Use the whole animal"), () -> {
            Configs.rendererConfig.pets3d.accept(style);
            Configs.rendererConfig.save();
        });
        int glow = on ? SEC : o ? 0xFF7CC8FF : CARD_EDGE;
        if (on || o) box(g, cx - 1, y - 1, cw + 2, ch + 2, glow & 0x60FFFFFF, 0);
        box(g, cx, y, cw, ch, glow, PANEL);
        String what = font.width(WHAT[i]) <= cw - 14 ? WHAT[i] : null;
        List<FormattedCharSequence> two = what != null ? List.of() : font.split(Component.literal(WHAT[i]), cw - 14);
        boolean tall = ch >= 110;
        // (two lines where there's room for them, else fewer words)
        int words = 17 + (what != null ? 11 : tall && two.size() == 2 ? 21 : 11), ph = ch - words - 2;
        // the picture, its middle, as big as fills it
        int pw = cw - 2;
        float k = Math.max(pw / (float) PIC_W, ph / (float) PIC_H);
        int sw = Math.min(PIC_W, Math.round(pw / k)), sh = Math.min(PIC_H, Math.round(ph / k));
        g.blit(RenderPipelines.GUI_TEXTURED, PICTURES, cx + 1, y + 1, i * PIC_W + (PIC_W - sw) / 2f, (PIC_H - sh) * 0.45f, pw, ph, sw, sh, PIC_W * 3, PIC_H);
        int ty = y + ch - words;
        g.fill(cx + 1, ty - 1, cx + cw - 1, y + ch - 1, on ? SEC_DARK : o ? 0xFF1E4468 : 0xFF0D1A2A);
        String name = i == 0 ? "Off" : style.displayName();
        g.text(font, StudioScreen.bold(name), cx + 7, ty + 4, HudInk.WHITE, false);
        if (on && font.width(name) + name.length() + font.width("Using") + 20 < cw) ink.right("Using", cx + cw - 7, ty + 4, 0xFF6BE37A);
        int c = on || o ? HudInk.WHITE : SAY;
        if (what != null) ink.text(what, cx + 7, ty + 15, c);
        else if (tall && two.size() == 2) for (int l = 0; l < 2; l++) g.text(font, two.get(l), cx + 7, ty + 15 + l * 10, c, false);
        else ink.text(ink.fit(SHORT[i], cw - 10), cx + 7, ty + 15, c);
    }

    @Override
    public Component hint() {
        return Component.literal(ink.hint != null ? ink.hint : "Click one to use it");
    }

    @Override public int footRoom() { return w - 72; }

    @Override public boolean click(double mx, double my) { return ink.click(mx, my); }

    @Override public boolean scrolled(double mx, double my, double dy) { return false; }

    @Override public boolean key(KeyEvent e) { return false; }
}
