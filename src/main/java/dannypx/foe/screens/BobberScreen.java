package dannypx.foe.screens;

import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.renderer.BobberModels;
import dannypx.foe.helper.BobberMesh;
import dannypx.foe.nearby_dispatcher.types.ModUserType;
import dannypx.foe.type.BobberModel;
import dannypx.foe.type.BobberShape;
import dannypx.foe.type.BobberStyle;
import dannypx.foe.type.CustomBobber;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * O → My look → Bobber: your bobber floating on a lake at dusk (drag it to turn it), and beside it every one you can
 * have, by kind, each as it really looks. Point at one to see it on the water, click it to use it. The other tab holds
 * the figures; Recolour turns the right side into a colour picker for the one you have on.
 */
public class BobberScreen extends StudioScreen {
    private enum Tab { BOBBERS, FIGURES, RECOLOUR }

    /// The kinds, and what's in each ("All" has them all; one not named here is under "All" only).
    private enum Kind {
        ALL("All"),
        PLAIN("Classic", BobberStyle.CUSTOM, BobberStyle.CLASSIC, BobberStyle.CHERRY, BobberStyle.OCEAN, BobberStyle.ICE, BobberStyle.LIME, BobberStyle.EMERALD, BobberStyle.MINT,
                BobberStyle.GOLD, BobberStyle.ROYAL, BobberStyle.MIDNIGHT, BobberStyle.SNOW, BobberStyle.DIAMOND, BobberStyle.RUBY),
        PATTERNS("Patterns", BobberStyle.RED_STRIPE, BobberStyle.BLUE_STRIPE, BobberStyle.GREEN_STRIPE, BobberStyle.PURPLE_STRIPE, BobberStyle.GOLD_STRIPE,
                BobberStyle.RED_POLKA, BobberStyle.BLUE_POLKA, BobberStyle.GREEN_POLKA, BobberStyle.PURPLE_POLKA, BobberStyle.CHECKERED, BobberStyle.PIXEL,
                BobberStyle.GRADIENT, BobberStyle.RAINBOW, BobberStyle.PASTEL, BobberStyle.TOXIC, BobberStyle.HEART, BobberStyle.CROWN, BobberStyle.ANCHOR),
        ANIMALS("Animals", BobberStyle.BEAR, BobberStyle.PANDA, BobberStyle.CALICO_CAT, BobberStyle.FOX, BobberStyle.FROG, BobberStyle.DUCK, BobberStyle.PIGGY, BobberStyle.COW, BobberStyle.CHICK,
                BobberStyle.SHEEP, BobberStyle.HUSKY, BobberStyle.HIPPO, BobberStyle.LADYBUG, BobberStyle.BEE),
        FOOD("Food", BobberStyle.STRAWBERRY, BobberStyle.WATERMELON, BobberStyle.PINEAPPLE, BobberStyle.ORANGE, BobberStyle.BLUEBERRY, BobberStyle.RED_MUSHROOM, BobberStyle.CANDY,
                BobberStyle.CANDY_CORN, BobberStyle.CANDY_CANE, BobberStyle.GINGERBREAD),
        NATURE("Nature", BobberStyle.GALAXY, BobberStyle.GALAXY_SWIRL, BobberStyle.SUNSET, BobberStyle.WAVE, BobberStyle.FOREST, BobberStyle.STAR, BobberStyle.CRESCENT, BobberStyle.SUN,
                BobberStyle.FIRE, BobberStyle.WATER_DROP, BobberStyle.LEAF, BobberStyle.LIGHTNING, BobberStyle.NIGHT_SKY, BobberStyle.BEACH, BobberStyle.LAVA),
        HOLIDAYS("Holidays", BobberStyle.CANDY_CANE, BobberStyle.SANTA_HAT, BobberStyle.GIFT, BobberStyle.GINGERBREAD, BobberStyle.SNOWMAN, BobberStyle.SNOWFLAKE, BobberStyle.PUMPKIN,
                BobberStyle.JACK_O_LANTERN, BobberStyle.GHOST, BobberStyle.SKULL, BobberStyle.WEB, BobberStyle.CANDY_CORN);

        final String name;
        final List<BobberStyle> in;

        Kind(String name, BobberStyle... in) {
            this.name = name;
            this.in = in.length == 0 ? List.of(BobberStyle.values()) : List.of(in);
        }
    }

    private static final int[] READY = {0xFFFFFF, 0x1E1E22, 0x8A8F99, 0xD8232A, 0xF28C1E, 0xF2C230, 0x3FAA3A, 0x36B5C8, 0x2F6FE0, 0x7A3CD0, 0xE85FA8, 0x8A5A2C, 0x7FD0F0, 0xFFB3C8, 0x8FF0C8, 0xF0E6D8};
    private static final float SIZE_MIN = 1f, SIZE_MAX = 50f;
    private static Kind kind = Kind.ALL;

    /// Under FOE+'s bobbers and 3D pets, always in sight.
    static final String NOT_THEIRS = "FOE+ is fan-made and not affiliated with FishOnMC.";

    private Tab tab = Tab.BOBBERS;
    private String search = "";
    private EditBox find;
    private float scroll = 0f, scrollTo = 0f;
    private boolean sizeChanged, sliding, barDrag;
    private String note = "";
    private boolean noteOk;
    private long noteAt;

    // the left side
    private int stageY, stageH, sizeY;
    // the right side: where the cards are
    private int gridY, gridH, cols, cardW, cardH;
    /// Where these come from, at the bottom of the window beside Done.
    private List<net.minecraft.util.FormattedCharSequence> from = List.of();

    // the bobber on the water
    private float yaw = -0.5f, pitch = 0.3f;
    private boolean turning;
    private long turnedAt;
    private double lastX, lastY;
    private long lastFrame;
    private Object shownNow;
    private long shownAt;

    // recolouring
    private int[] colours = {};
    private int part = 0;
    private long partAt;
    private ColourField field;

    public BobberScreen(Screen parent) {
        super(parent, "Bobber");
        if (figure() != BobberModel.OFF) tab = Tab.FIGURES;
    }

    /// Opened on the figures.
    public static BobberScreen figures(Screen parent) {
        BobberScreen s = new BobberScreen(parent);
        s.tab = Tab.FIGURES;
        return s;
    }

    private static BobberStyle style() {
        return Configs.rendererConfig.bobberStyle.get();
    }

    private static BobberModel figure() {
        return Configs.rendererConfig.bobberModel.get();
    }

    private static boolean round() {
        return Configs.rendererConfig.bobberShape.get() == BobberShape.ROUND;
    }

    /// What's on your line: a figure, or a style.
    private static Object worn() {
        return figure() != BobberModel.OFF ? figure() : style();
    }

    private static String name(Object o) {
        return o instanceof BobberModel m ? m == BobberModel.OFF ? "No figure" : m.displayName() : ((BobberStyle) o).displayName();
    }

    //region Layout
    @Override
    protected void init() {
        super.init();
        int bottom = wy + wh - PAD, bh = 20;
        // the left: the water, then its name, the size, whether it turns, its shape and the codes
        int controls = 28 + 24 + 17 + 2 * (bh + 4) - 4;
        stageY = wy + PAD;
        stageH = bottom - controls - stageY;
        sizeY = stageY + stageH + 28;
        int y = sizeY + 24 + 17, third = (lw - 8) / 3;
        if (figure() == BobberModel.OFF && tab != Tab.FIGURES || tab == Tab.RECOLOUR) {
            for (BobberShape s : BobberShape.values()) {
                boolean on = (s == BobberShape.ROUND) == round();
                add(new Btn(s == BobberShape.ROUND ? "Round" : "Block", lx + (s == BobberShape.ROUND ? third + 4 : 0), y, third, bh, on, false, true,
                        s == BobberShape.ROUND ? "Round, like a real float" : "The block bobber", () -> shape(s)));
            }
            boolean can = style() == BobberStyle.CUSTOM || CustomBobber.recolourable(style());
            add(new Btn("Recolor", lx + 2 * (third + 4), y, lw - 2 * (third + 4), bh, tab == Tab.RECOLOUR, false, can,
                    can ? "Your " + name(style()) + " in your own colors" : name(style()) + " is made of blends, so it can't be recolored", () -> { if (tab == Tab.RECOLOUR) tab(Tab.BOBBERS); else recolour(); }));
        }
        int half = (lw - 4) / 2;
        add(new Btn("Copy code", lx, y + bh + 4, half, bh, false, false, true, "Your bobber, its shape and colors, as a code to send a friend", () -> {
            minecraft.keyboardHandler.setClipboard(CustomBobber.shareCode());
            note("Copied! Send it to a friend", true);
        }));
        add(new Btn("Paste code", lx + half + 4, y + bh + 4, lw - half - 4, bh, false, false, true, "Use a friend's bobber code (copy it first)", () -> {
            String why = CustomBobber.useShareCode(minecraft.keyboardHandler.getClipboard());
            note(why == null ? "Their bobber is yours now" : why, why == null);
            if (why == null) {
                forget();
                tab = figure() != BobberModel.OFF ? Tab.FIGURES : Tab.BOBBERS;
                rebuildWidgets();
            }
        }));

        add(new Btn("Done", wx + ww - PAD - 64, bottom - 20, 64, 20, false, true, true, null, this::onClose));
        find = null;
        if (tab == Tab.RECOLOUR) {
            initRecolour(bottom);
            return;
        }
        // the tabs, the search, and the kinds
        int ty = wy + PAD;
        add(new Btn("Bobbers", rx, ty, 72, 22, tab == Tab.BOBBERS, false, true, null, () -> tab(Tab.BOBBERS)));
        add(new Btn("Figures", rx + 76, ty, 72, 22, tab == Tab.FIGURES, false, true, null, () -> tab(Tab.FIGURES)));
        int cy = ty + 28;
        if (tab == Tab.BOBBERS) {
            int fw = Math.min(130, rw - 156);
            if (fw >= 50) {
                find = new EditBox(font, rx + rw - fw + 17, ty + 7, fw - 22, 10, Component.literal("Search"));
                find.setBordered(false);
                find.setMaxLength(30);
                String all = "Search " + BobberStyle.values().length + " bobbers";
                find.setHint(Component.literal(font.width(all) <= fw - 24 ? all : "Search").withColor(DIM));
                find.setTextColor(TITLE);
                find.setValue(search);
                find.setResponder(t -> {
                    if (t.equals(search)) return;
                    search = t;
                    scroll = scrollTo = 0f;
                });
                addRenderableWidget(find);
            }
            int x = rx, extra = 0, all = 0;
            for (Kind k : Kind.values()) all += font.width(k.name) + 12 + 3;
            // (room left over: shared out, so they end where the cards do)
            if (all - 3 < rw) extra = (rw - all + 3) / Kind.values().length;
            for (Kind k : Kind.values()) {
                int w = font.width(k.name) + 12 + extra;
                if (x + w > rx + rw + 2) { x = rx; cy += 20; }
                add(new Btn(k.name, x, cy, w, 17, kind == k, false, true, null, () -> {
                    kind = k;
                    search = "";
                    scroll = scrollTo = 0f;
                    rebuildWidgets();
                }));
                x += w + 3;
            }
            cy += 23;
        } else cy += 14;
        gridY = cy;
        boolean figures = tab == Tab.FIGURES;
        from = new ArrayList<>(font.split(Component.literal(figures ? "Figures by the makers named on the left, added with the help of AI." : "FOE+'s own bobbers, made with the help of AI."), rw - 72));
        from.addAll(font.split(Component.literal(NOT_THEIRS), rw - 72));
        gridH = bottom - Math.max(20, from.size() * 10) - 6 - gridY;
        cols = figures ? Math.max(2, Math.min(3, rw / 130)) : Math.max(3, rw / 88);
        cardW = (rw - 7 - (cols - 1) * 5) / cols;
        int rows = figures ? Math.max(1, (BobberModel.values().length + cols - 1) / cols) : 1;
        cardH = figures ? Math.max(70, Math.min(150, (gridH - (rows - 1) * 5) / rows)) : 72;
        scrollTo = Math.max(0f, Math.min(scrollTo, mostScroll()));
        scroll = scrollTo;
    }

    private void tab(Tab to) {
        tab = to;
        scroll = scrollTo = 0f;
        rebuildWidgets();
    }

    private void note(String text, boolean ok) {
        note = text;
        noteOk = ok;
        noteAt = net.minecraft.util.Util.getMillis();
    }

    /// The cards shown now.
    private List<Object> cards() {
        if (tab == Tab.FIGURES) return List.of((Object[]) BobberModel.values());
        List<Object> out = new ArrayList<>();
        String q = search.trim().toLowerCase(Locale.ROOT);
        for (BobberStyle s : q.isEmpty() ? kind.in : Kind.ALL.in) if (s.displayName().toLowerCase(Locale.ROOT).contains(q)) out.add(s);
        return out;
    }

    private int mostScroll() {
        int rows = (cards().size() + cols - 1) / cols;
        return Math.max(0, rows * (cardH + 5) - 5 - gridH);
    }

    private int cardX(int i) {
        return rx + i % cols * (cardW + 5);
    }

    private int cardY(int i) {
        return gridY + i / cols * (cardH + 5) - Math.round(scroll);
    }

    private Object cardAt(double mx, double my) {
        if (tab == Tab.RECOLOUR || !over(mx, my, rx, gridY, rw, gridH)) return null;
        List<Object> all = cards();
        for (int i = 0; i < all.size(); i++) if (over(mx, my, cardX(i), cardY(i), cardW, cardH)) return all.get(i);
        return null;
    }
    //endregion

    //region Choosing
    private void use(Object o) {
        var cfg = Configs.rendererConfig;
        if (o instanceof BobberModel m) cfg.bobberModel.accept(m);
        else {
            cfg.bobberStyle.accept((BobberStyle) o);
            cfg.bobberModel.accept(BobberModel.OFF);
        }
        // picking one means you want the 3D bobber
        if (!cfg.showNewFishingHook.get()) cfg.showNewFishingHook.accept(true);
        cfg.save();
        ModUserType.announceBobber();
        // your own colours: straight to picking them
        if (o == BobberStyle.CUSTOM) recolour();
        else rebuildWidgets();
    }

    private void shape(BobberShape s) {
        Configs.rendererConfig.bobberShape.accept(s);
        Configs.rendererConfig.bobberModel.accept(BobberModel.OFF);
        Configs.rendererConfig.save();
        ModUserType.announceBobber();
        forget();
        rebuildWidgets();
    }
    //endregion

    //region Recolouring
    private void recolour() {
        BobberStyle s = style();
        int[] own = CustomBobber.own(s), start = own != null ? own : CustomBobber.originals(s);
        colours = new int[CustomBobber.partCount(s)];
        for (int k = 0; k < colours.length; k++) colours[k] = CustomBobber.tame(k < start.length ? start[k] : 0xFFFFFF);
        part = 0;
        partAt = net.minecraft.util.Util.getMillis();
        field = new ColourField(colours[0], READY, CustomBobber::tame, c -> colours[part] = c);
        tab(Tab.RECOLOUR);
    }

    private String partName(int p) {
        if (style() == BobberStyle.CUSTOM) return p == 0 ? "Body" : "Stripe";
        return p == 0 ? "Main" : colours.length == 2 ? "Second" : "Part " + (p + 1);
    }

    private void initRecolour(int bottom) {
        int y = wy + PAD + 34, n = colours.length, w = (rw - (n - 1) * 5) / n;
        for (int i = 0; i < n; i++) {
            int p = i;
            add(new Btn(partName(i), rx + i * (w + 5), y, w, 24, i == part, false, true, null, () -> {
                part = p;
                partAt = net.minecraft.util.Util.getMillis();
                field.set(colours[p]);
                rebuildWidgets();
            }));
        }
        y += 34;
        addRenderableWidget(field.place(font, rx, y, rw, bottom - 30 - y));
        buttons.removeIf(b -> b.main());
        int by = bottom - 20;
        add(new Btn("Save", rx + rw - 70, by, 70, 20, false, true, true, null, () -> {
            CustomBobber.setOwn(style(), colours.clone());
            Configs.rendererConfig.save();
            ModUserType.announceBobber();
            forget();
            tab(Tab.BOBBERS);
        }));
        button("Cancel", rx + rw - 144, by, 70, 20, () -> tab(Tab.BOBBERS));
        String back = rw >= 300 ? "Original colors" : "Original";
        button(back, rx, by, font.width(back) + 16, 20, () -> {
            int[] o = CustomBobber.originals(style());
            for (int k = 0; k < colours.length; k++) colours[k] = CustomBobber.tame(k < o.length ? o[k] : 0xFFFFFF);
            field.set(colours[part]);
        });
    }
    //endregion

    //region Pictures
    /// One drawn: a card's, or the one on the water.
    private static final class Picture {
        DynamicTexture texture;
        Identifier id;
        int size;
        int[] pixels;
        float[] depth;
        float yaw = Float.NaN;
        /// What it shows, and when it was last drawn.
        Object what;
        long at;
    }

    private final Map<Object, Picture> pictures = new HashMap<>();
    private static int made = 0;
    private static final BobberMesh BLOCK = BobberMesh.bobber(false), BALL = BobberMesh.bobber(true);
    private final Map<Object, int[]> textures = new HashMap<>();
    /// How many cards' pictures were drawn this frame (a few at a time, so opening it never stutters).
    private int drawnNow = 0;

    /// Your colours or shape changed: every picture afresh.
    private void forget() {
        for (Picture p : pictures.values()) p.yaw = Float.NaN;
        textures.clear();
    }

    private static int[] styleTexture(BobberStyle s, int[] c, int flashPart, float flash) {
        int[] out = new int[BobberMesh.TEX_W * BobberMesh.TEX_H];
        for (int y = 0; y < BobberMesh.TEX_H - 1; y++) for (int x = 0; x < BobberMesh.TEX_W; x++) {
            int q = CustomBobber.colourAt(s, x, y, c);
            if (q != 0 && flash > 0f && CustomBobber.partAt(s, x, y) == flashPart + 1) q = mix(q, 0xFFFFFF, flash);
            out[y * BobberMesh.TEX_W + x] = q;
        }
        for (int x = 0; x < BobberMesh.TEX_W; x++) out[(BobberMesh.TEX_H - 1) * BobberMesh.TEX_W + x] = 0xFF3A3C48;
        return out;
    }

    private record Skin(int[] tex, int w, int h) {}

    private final Map<BobberModel, Skin> skins = new HashMap<>();

    private Skin skin(BobberModel m) {
        return skins.computeIfAbsent(m, k -> {
            try (var in = minecraft.getResourceManager().open(k.texture()); NativeImage img = NativeImage.read(in)) {
                int[] tex = new int[img.getWidth() * img.getHeight()];
                for (int y = 0, i = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) tex[i++] = img.getPixel(x, y);
                return new Skin(tex, img.getWidth(), img.getHeight());
            } catch (Exception e) {
                dannypx.foe.helper.Safe.report("BobberScreen.skin", e);
                return new Skin(new int[]{0}, 1, 1);
            }
        });
    }

    /// Draws `what` (a style or a figure) turned by `yaw`, `size` by `size`, with `wet` rows from there down under water
    /// (below 0: none are).
    private void picture(GuiGraphicsExtractor g, Object key, Object what, int x, int y, int size, float yaw, float pitch, int wet, boolean always) {
        int want = Math.max(16, Math.min(640, (int) Math.round(size * MenuScale.gui())));
        Picture p = pictures.computeIfAbsent(key, k -> new Picture());
        var tm = minecraft.getTextureManager();
        if (p.size != want) {
            if (p.id != null) tm.release(p.id);
            p.size = want;
            p.pixels = new int[want * want];
            p.depth = new float[want * want];
            p.texture = new DynamicTexture(() -> "FOE+ bobber picture", new NativeImage(want, want, true));
            p.id = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "bobber_picture/" + made++);
            tm.register(p.id, p.texture);
            p.yaw = Float.NaN;
        }
        // (the big one turns and ripples all the time: 80 times a second is plenty, however fast the game goes)
        long drawnAt = System.nanoTime();
        if (always ? p.what != what || Float.isNaN(p.yaw) || drawnAt - p.at > 12_000_000L : p.yaw != yaw) {
            p.what = what;
            p.at = drawnAt;
            if (!always && drawnNow >= 8 && Float.isNaN(p.yaw)) return;
            drawnNow++;
            p.yaw = yaw;
            if (what instanceof BobberModel m && m != BobberModel.OFF) {
                BobberMesh mesh = BobberModels.mesh(m);
                if (mesh == null) return;
                Skin s = skin(m);
                mesh.draw(p.pixels, p.depth, want, yaw, pitch, s.tex(), s.w(), s.h());
            } else {
                BobberStyle s = what instanceof BobberStyle b ? b : style();
                int[] tex;
                if (key == this && tab == Tab.RECOLOUR) {
                    // the part you're on lights up for a moment when you pick it
                    float f = Math.max(0f, 1f - (net.minecraft.util.Util.getMillis() - partAt) / 900f);
                    tex = styleTexture(s, colours, part, (float) (0.75 * f * Math.abs(Math.cos(f * 7))));
                } else tex = textures.computeIfAbsent(s, k -> styleTexture(s, CustomBobber.own(s), -1, 0f));
                var look = dannypx.foe.helper.BobberParts.of(s);
                (look != null ? round() ? look.round() : look.block() : round() ? BALL : BLOCK).draw(p.pixels, p.depth, want, yaw, pitch, tex, BobberMesh.TEX_W, BobberMesh.TEX_H);
            }
            NativeImage img = p.texture.getPixels();
            if (img == null) return;
            int line = wet < 0 ? want : (int) (wet * (long) want / size);
            float t = net.minecraft.util.Util.getMillis() / 260f;
            for (int j = 0, k = 0; j < want; j++) {
                // under water: bent a little by the ripples, the water's colour over it, fading with depth
                int bend = j <= line ? 0 : Math.round((float) Math.sin(j * 9f / want * 4 + t) * want / 110f);
                float deep = j <= line ? 0f : (j - line) / (float) Math.max(1, want - line);
                for (int i = 0; i < want; i++, k++) {
                    int c = bend == 0 ? p.pixels[k] : i - bend < 0 || i - bend >= want ? 0 : p.pixels[k - bend];
                    if (c != 0 && j > line) c = mix(c, 0x5A2C7E, 0.38f + 0.3f * deep) & 0xFFFFFF | (int) (215 - 120 * deep) << 24;
                    img.setPixel(i, j, c);
                }
            }
            p.texture.upload();
        }
        g.blit(RenderPipelines.GUI_TEXTURED, p.id, x, y, 0f, 0f, size, size, want, want, want, want);
    }
    //endregion

    //region Drawing
    @Override
    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        long now = net.minecraft.util.Util.getMillis();
        float dt = lastFrame == 0L ? 0f : Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        drawnNow = 0;
        if (!turning && now - turnedAt > 1200L) yaw += dt * 0.55f;
        scroll += (scrollTo - scroll) * Math.min(1f, dt * 16f);
        if (Math.abs(scroll - scrollTo) < 0.5f) scroll = scrollTo;

        Object at = barDrag || sliding || turning ? null : cardAt(mouseX, mouseY);
        if (at == BobberModel.OFF) at = style();
        Object show = at != null ? at : tab == Tab.RECOLOUR ? style() : worn();
        if (show != shownNow) {
            shownNow = show;
            shownAt = now;
        }
        water(g, show, now);
        words(g, show, at != null && at != worn(), mouseX, mouseY, now);
        if (tab == Tab.RECOLOUR) {
            g.pose().pushMatrix();
            g.pose().translate(rx, wy + PAD + 2);
            g.pose().scale(2f, 2f);
            g.text(font, bold(fit(style() == BobberStyle.CUSTOM ? "Your own bobber" : name(style()), rw / 2 - 20)), 0, 0, 0xFFFFFFFF, true);
            g.pose().popMatrix();
            g.text(font, "Pick a part, then its color. Neon ones come out softer.", rx, wy + PAD + 22, DIM, false);
            field.draw(g, font, mouseX, mouseY);
            return;
        }
        if (find != null) {
            int fw = Math.min(130, rw - 156);
            box(g, rx + rw - fw, wy + PAD, fw, 22, find.isFocused() ? ACCENT : EDGE, WELL);
            FoeMainScreen.lens(g, rx + rw - fw + 6, wy + PAD + 8, DIM);
        }
        if (tab == Tab.FIGURES) g.text(font, fit("In place of your bobber. Everyone with FOE+ sees it.", rw), rx, wy + PAD + 28, DIM, false);

        List<Object> all = cards();
        g.enableScissor(rx - 1, gridY, rx + rw + 1, gridY + gridH);
        for (int i = 0; i < all.size(); i++) {
            int y = cardY(i);
            if (y + cardH < gridY || y > gridY + gridH) continue;
            card(g, all.get(i), cardX(i), y, over(mouseX, mouseY, cardX(i), y, cardW, cardH) && over(mouseX, mouseY, rx, gridY, rw, gridH), now);
        }
        g.disableScissor();
        if (all.isEmpty()) g.centeredText(font, "No bobber is called that", rx + rw / 2, gridY + gridH / 2 - 4, DIM);
        int most = mostScroll();
        if (most > 0) {
            int bh = Math.max(20, gridH * gridH / (gridH + most)), by = gridY + Math.round((gridH - bh) * scroll / most);
            g.fill(rx + rw - 3, gridY, rx + rw, gridY + gridH, 0xFF071220);
            g.fill(rx + rw - 3, by, rx + rw, by + bh, barDrag ? 0xFF7CC8FF : 0xFF3E6C94);
        }
        int y = wy + wh - PAD - Math.max(20, from.size() * 10) + (from.size() < 2 ? 6 : 1);
        for (var l : from) {
            g.text(font, l, rx, y, SOFT, false);
            y += 10;
        }
    }

    /// The lake with `show` floating on it.
    private void water(GuiGraphicsExtractor g, Object show, long now) {
        g.enableScissor(lx, stageY, lx + lw, stageY + stageH);
        stage(g, false, lx, stageY, lw, stageH, 0.36f);
        float pop = Math.min(1f, (now - shownAt) / 220f);
        // it comes in with a little bounce
        float grow = 1f - 0.16f * (float) (Math.pow(1 - pop, 2) * Math.cos(pop * 5));
        int size = Math.round(Math.min(stageH * 0.84f, lw * 0.92f) * grow);
        boolean figure = show instanceof BobberModel;
        float t = now / 1000f;
        int cx = lx + lw / 2, line = stageY + Math.round(stageH * 0.62f), bob = Math.round((float) Math.sin(t * 1.7f) * 2f);
        // (one with a face floats high enough to see it)
        var look = show instanceof BobberStyle b ? dannypx.foe.helper.BobberParts.of(b) : null;
        var mesh = look == null ? null : round() ? look.round() : look.block();
        int wet = Math.round(size * (figure ? 0.74f : look == null ? 0.5f : mesh.down(look.front() ? 0.64f : 0.5f))) - bob, y = line - wet;
        rings(g, cx, line, size, t, true);
        // its line, from the top of it off to you
        if (!figure) {
            int c = dannypx.foe.screens.element.hud.GameXpBar.parse(Configs.rendererConfig.fishingLineColor.get());
            int colour = 0xFF000000 | (c < 0 ? 0xF2E6FF : c), y0 = y + Math.round(size * (mesh == null ? 0.13f : mesh.down(0.13f))), x1 = lx + lw, y1 = stageY + 6;
            for (int i = 0; i <= 90; i++) {
                float q = i / 90f, lxx = cx + (x1 - cx) * q, lyy = y0 + (y1 - y0) * (float) Math.pow(q, 1.7) + 0f;
                g.fill(Math.round(lxx), Math.round(lyy), Math.round(lxx) + 1, Math.round(lyy) + 2, colour);
            }
        }
        picture(g, this, show, cx - size / 2, y, size, yaw, pitch, wet, true);
        rings(g, cx, line, size, t, false);
        g.disableScissor();
        frame(g, lx, stageY, lw, stageH);
        if (now - noteAt < 3500L && !note.isEmpty()) {
            int w = Math.min(lw - 12, font.width(note) + 14);
            box(g, lx + (lw - w) / 2, stageY + 7, w, 17, noteOk ? 0xFF2F9E57 : 0xFFB8434A, 0xF0071220);
            g.centeredText(font, fit(note, w - 8), lx + lw / 2, stageY + 12, noteOk ? GREEN : 0xFFFF9A9A);
        } else if (now - turnedAt < 0 || turnedAt == 0L) {
            // (until you've turned it once)
            g.centeredText(font, "Drag to turn it", lx + lw / 2, stageY + stageH - 13, 0xB0FFFFFF);
        }
    }

    /// Ripples running out from it: the far halves behind it, the near ones in front.
    private void rings(GuiGraphicsExtractor g, int cx, int cy, int size, float t, boolean far) {
        for (int k = 0; k < 3; k++) {
            float p = (t / 3.2f + k / 3f) % 1f, r = size * (0.2f + 0.36f * p);
            int a = (int) (190 * (1 - p) * Math.min(1f, p * 6)) << 24;
            if (a >>> 24 < 8) continue;
            for (int d = 0; d < 180; d += 3) {
                double ang = Math.toRadians(far ? 180 + d : d);
                int x = cx + (int) Math.round(Math.cos(ang) * r), y = cy + (int) Math.round(Math.sin(ang) * r * 0.24);
                g.fill(x, y, x + 2, y + 1, a | 0xFFE2F4);
            }
        }
    }

    /// Its name, whether it's yours, and its size.
    private void words(GuiGraphicsExtractor g, Object show, boolean trying, int mouseX, int mouseY, long now) {
        int y = stageY + stageH + 5;
        g.text(font, bold(fit(name(show), lw - 6)), lx + 2, y, 0xFFFFFFFF, true);
        String state = tab == Tab.RECOLOUR ? "Not saved yet" : trying ? "Click it to use it" : "On your line";
        g.fill(lx + 2, y + 14, lx + 6, y + 18, trying ? 0xFFFFC23A : tab == Tab.RECOLOUR ? ACCENT : 0xFF4FD06A);
        g.text(font, state, lx + 10, y + 12, trying ? 0xFFFFD87A : tab == Tab.RECOLOUR ? SOFT : GREEN, false);
        // who made it
        String maker = show instanceof BobberModel m && m.maker() != null ? "Made by " + m.maker() : null;
        boolean beside = maker != null && 10 + font.width(state) + 8 + font.width(maker) <= lw - 2;
        if (beside) g.text(font, maker, lx + lw - 2 - font.width(maker), y + 12, SOFT, false);

        // how big yours is drawn
        float v = Math.max(SIZE_MIN, Math.min(SIZE_MAX, Configs.rendererConfig.bobberScale.get()));
        String size = (v == (int) v ? String.valueOf((int) v) : String.valueOf(v)) + "x";
        int[] s = slider();
        boolean hot = sliding || over(mouseX, mouseY, s[0] - 4, s[1] - 7, s[2] + 8, 15);
        g.text(font, "Size", lx + 2, sizeY + 4, TEXT, false);
        int k = Math.round((v - SIZE_MIN) / (SIZE_MAX - SIZE_MIN) * s[2]);
        g.fill(s[0], s[1], s[0] + s[2], s[1] + 2, 0xFF34506C);
        g.fill(s[0], s[1], s[0] + k, s[1] + 2, ACCENT);
        box(g, s[0] + k - 3, s[1] - 4, 6, 10, hot ? 0xFFFEFEFE : 0xFF7CC8FF, 0xFF3A92D6);
        g.text(font, size, lx + lw - 2 - font.width(size), sizeY + 4, TITLE, false);
        if (hot && !sliding) tip("How big your own bobber is drawn. Only you see it");
        // whether one with a front keeps turning to you
        {
            boolean over = over(mouseX, mouseY, lx, sizeY + 17, lw, 16);
            g.text(font, "Turn to face you", lx + 2, sizeY + 21, over ? 0xFFFEFEFE : TEXT, false);
            ToggleSwitch.draw(g, lx + lw - 28, sizeY + 18, 26, 13, Configs.rendererConfig.bobberFacesYou.get(), "bobber faces you");
            if (over) tip("Animals and figures keep turning to whoever cast them. Off: they sit still");
        }
        if ((figure() != BobberModel.OFF || tab == Tab.FIGURES) && tab != Tab.RECOLOUR) {
            // (on a small screen the maker goes here instead)
            boolean credit = maker != null && !beside;
            String a = credit ? maker : figure() == BobberModel.OFF ? "Click a figure to use it" : null;
            if (a != null) g.centeredText(font, fit(a, lw - 4), lx + lw / 2, sizeY + 47, credit ? SOFT : DIM);
        }
    }

    private int[] slider() {
        return new int[]{lx + 30, sizeY + 7, lw - 30 - 34};
    }

    private void card(GuiGraphicsExtractor g, Object o, int x, int y, boolean hot, long now) {
        boolean on = o instanceof BobberModel m ? m == figure() : o == style() && figure() == BobberModel.OFF;
        int glow = on ? 0xFF4FD06A : hot ? 0xFF7CC8FF : 0xFF23425F;
        if (hot || on) box(g, x - 1, y - 1, cardW + 2, cardH + 2, glow & 0x60FFFFFF, 0);
        box(g, x, y, cardW, cardH, glow, 0xFF101F32);
        // lit from behind, a little more when you point at it
        g.fillGradient(x + 1, y + 1, x + cardW - 1, y + cardH - 14, hot ? 0xFF2A5580 : 0xFF1B3654, 0xFF101F32);
        int pic = Math.min(cardW - 8, cardH - 18), px = x + (cardW - pic) / 2, py = y + 2 + (hot ? -1 : 0);
        float turn = hot ? (now % 100000L) / 1000f * 1.6f : o instanceof BobberModel ? 0.5f : -0.36f;
        picture(g, o, o, px, py, pic, turn, 0.3f, -1, hot);
        // (back as it was once you've left it)
        String name = name(o);
        g.fill(x + 1, y + cardH - 14, x + cardW - 1, y + cardH - 1, on ? 0xFF1C5437 : hot ? 0xFF1E4468 : 0xFF0D1A2A);
        g.centeredText(font, fit(name, cardW - 4), x + cardW / 2, y + cardH - 11, on || hot ? 0xFFFFFFFF : TEXT);
        if (font.width(name) > cardW - 4 && hot) tip(name);
        if (on) {
            box(g, x + cardW - 15, y + 3, 12, 12, 0xFF1C5437, 0xFF4FD06A);
            for (int[] p : new int[][]{{3, 6}, {4, 7}, {5, 8}, {6, 7}, {7, 6}, {8, 5}, {9, 4}}) g.fill(x + cardW - 15 + p[0] - 1, y + 3 + p[1] - 2, x + cardW - 15 + p[0], y + 3 + p[1], 0xFF06351A);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        // the parts' colours, on their buttons
        if (tab == Tab.RECOLOUR) for (Btn b : buttons) for (int i = 0; i < colours.length; i++)
            if (b.h() == 24 && b.text().equals(partName(i))) box(g, b.x() + 5, b.y() + 5, 14, 14, 0xFF071220, dannypx.foe.helper.Swatch.solid(colours[i]));
    }
    //endregion

    //region Input
    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        double mx = e.x(), my = e.y();
        if (super.mouseClicked(e, twice)) return true;
        if (e.button() != 1) return false;
        if (find != null && over(mx, my, rx + rw - 130, wy + PAD, 130, 22)) {
            setFocused(find);
            return true;
        }
        if (over(mx, my, lx, stageY, lw, stageH)) {
            turning = true;
            lastX = mx;
            lastY = my;
            return true;
        }
        int[] s = slider();
        if (over(mx, my, s[0] - 4, s[1] - 7, s[2] + 8, 15)) {
            sliding = true;
            slide(mx);
            return true;
        }
        if (over(mx, my, lx, sizeY + 17, lw, 16)) {
            click();
            Configs.rendererConfig.bobberFacesYou.accept(!Configs.rendererConfig.bobberFacesYou.get());
            Configs.rendererConfig.save();
            return true;
        }
        if (tab == Tab.RECOLOUR) return field.click(mx, my);
        if (mostScroll() > 0 && over(mx, my, rx + rw - 5, gridY, 7, gridH)) {
            barDrag = true;
            bar(my);
            return true;
        }
        Object o = cardAt(mx, my);
        if (o == null) return false;
        click();
        use(o);
        return true;
    }

    private void slide(double mx) {
        int[] s = slider();
        float v = SIZE_MIN + (float) Math.max(0, Math.min(1, (mx - s[0]) / s[2])) * (SIZE_MAX - SIZE_MIN);
        Configs.rendererConfig.bobberScale.validateAndSet(Math.round(v * 2) / 2f);
        sizeChanged = true;
    }

    private void bar(double my) {
        int most = mostScroll(), bh = Math.max(20, gridH * gridH / (gridH + most));
        scroll = scrollTo = (float) Math.max(0, Math.min(most, (my - gridY - bh / 2.0) / Math.max(1, gridH - bh) * most));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
        if (turning) {
            yaw += (float) (e.x() - lastX) * 0.025f;
            pitch = Math.max(-0.5f, Math.min(1.1f, pitch + (float) (e.y() - lastY) * 0.015f));
            lastX = e.x();
            lastY = e.y();
            turnedAt = net.minecraft.util.Util.getMillis();
            return true;
        }
        if (sliding) { slide(e.x()); return true; }
        if (barDrag) { bar(e.y()); return true; }
        if (tab == Tab.RECOLOUR && field.drag(e.x(), e.y())) return true;
        return super.mouseDragged(e, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent e) {
        turning = sliding = barDrag = false;
        if (field != null) field.release();
        return super.mouseReleased(e);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (tab == Tab.RECOLOUR) return false;
        scrollTo = (float) Math.max(0, Math.min(mostScroll(), scrollTo - v * (cardH + 5) * 0.6));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_ESCAPE) {
            // a step back first: out of the colours, out of the search
            if (tab == Tab.RECOLOUR) { tab(Tab.BOBBERS); return true; }
            if (!search.isEmpty() && find != null) { find.setValue(""); return true; }
        }
        return super.keyPressed(e);
    }
    //endregion

    @Override
    public void removed() {
        if (sizeChanged) Configs.rendererConfig.save();
        sizeChanged = false;
        for (Picture p : pictures.values()) if (p.id != null) minecraft.getTextureManager().release(p.id);
        pictures.clear();
        if (field != null) field.close();
        super.removed();
    }
}
