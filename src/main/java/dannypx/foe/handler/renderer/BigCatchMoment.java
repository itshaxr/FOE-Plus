package dannypx.foe.handler.renderer;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.item.FishTagObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/**
 * The big catch moment, from tacklebox by landofif (MIT, used with permission): when you catch a big one, a soft glow
 * in its colour fades in and out at the screen edges. Nothing moves, shakes or flashes. Its sounds are in
 * O → Settings → Sounds (Catches), with FOE+'s other sounds.
 * Settings: Catches → Big Catch Glow.
 */
public final class BigCatchMoment {
    private BigCatchMoment() {}

    /// The kinds that count, in their order when a fish fits several, with the server's colour of each.
    public enum Kind {
        FABLED(0x82171E), CANDY_CANE(0xE8202A), TROPHY(0xD5BF3B), MYTHICAL(0xC93832), GIGANTIC(0xAF3333),
        LEGENDARY(0xFFAA00), ALBINO(0xF2F2F2), MELANISTIC(0x7B3FC4);

        public final int rgb;

        Kind(int rgb) { this.rgb = rgb; }

        /// Its glow: the colour picked for it here; albino, melanistic, trophy and fabled otherwise follow the
        /// variant pulse's; else its own.
        public int colour() {
            var c = dannypx.foe.config.Configs.hudConfig;
            String hex = switch (this) {
                case FABLED -> or(c.bigCatchFabledColor.get(), c.variantFabledColor.get());
                case CANDY_CANE -> "";   // always the variant pulse's candy cane (no colour to pick)
                case TROPHY -> or(c.bigCatchTrophyColor.get(), c.variantTrophyColor.get());
                case ALBINO -> or(c.bigCatchAlbinoColor.get(), c.variantAlbinoColor.get());
                case MELANISTIC -> or(c.bigCatchMelanisticColor.get(), c.variantMelanisticColor.get());
                case MYTHICAL -> c.bigCatchMythicalColor.get();
                case GIGANTIC -> c.bigCatchGiganticColor.get();
                case LEGENDARY -> c.bigCatchLegendaryColor.get();
            };
            int p = dannypx.foe.screens.element.hud.GameXpBar.parse(hex);
            return p >= 0 ? p : rgb;
        }

        /// What it shows with nothing picked here: the variant pulse's colour for the four variants, else its own.
        public int colourIgnoringOwn() {
            var c = dannypx.foe.config.Configs.hudConfig;
            String hex = switch (this) {
                case FABLED -> c.variantFabledColor.get();
                case TROPHY -> c.variantTrophyColor.get();
                case ALBINO -> c.variantAlbinoColor.get();
                case MELANISTIC -> c.variantMelanisticColor.get();
                default -> "";
            };
            int p = dannypx.foe.screens.element.hud.GameXpBar.parse(hex);
            return p >= 0 ? p : rgb;
        }

        /// Its own pick if it has one, else the variant pulse's.
        private static String or(String own, String variant) {
            return dannypx.foe.screens.element.hud.GameXpBar.parse(own) >= 0 ? own : variant;
        }
    }

    static final long GLOW_IN = 150, GLOW_HOLD = 150, GLOW_OUT = 300;
    static final Identifier EDGE_GLOW = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/edge_glow.png");
    static final int GLOW_TEX = 256;

    private static Kind kind;
    private static long at;

    /// The first kind this fish fits that is switched on, or null.
    static Kind kind(String rarity, String variant, String size) {
        var c = Configs.hudConfig;
        rarity = lower(rarity);
        variant = lower(variant);
        size = lower(size);
        for (Kind k : Kind.values()) {
            boolean fits = switch (k) {
                case FABLED -> variant.equals("fabled") && c.bigCatchFabled.get();
                case CANDY_CANE -> variant.replaceAll("[^a-z]", "").equals("candycane") && c.bigCatchCandyCane.get();
                case TROPHY -> variant.equals("trophy") && c.bigCatchTrophy.get();
                case MYTHICAL -> rarity.equals("mythical") && c.bigCatchMythical.get();
                case GIGANTIC -> size.equals("gigantic") && c.bigCatchGigantic.get();
                case LEGENDARY -> rarity.equals("legendary") && c.bigCatchLegendary.get();
                case ALBINO -> variant.equals("albino") && c.bigCatchAlbino.get();
                case MELANISTIC -> variant.equals("melanistic") && c.bigCatchMelanistic.get();
            };
            if (fits) return k;
        }
        return null;
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    /// A fish was caught: starts its moment if it's a big one.
    public static void onCatch(FishTagObject fish) {
        if (fish == null || !Configs.hudConfig.bigCatchOn.get()) return;
        Kind k = kind(fish.getRarity(), fish.getVariant(), fish.getFishSize());
        if (k == null) return;
        kind = k;
        at = System.currentTimeMillis();
    }

    /// The glow {@code t} ms into the moment, {@code peak} at most, the whole thing stretched by {@code length}.
    static float glow(long t, float peak, float length) {
        float in = GLOW_IN * length, hold = GLOW_HOLD * length, out = GLOW_OUT * length;
        if (t < 0 || t >= in + hold + out) return 0;
        if (t < in) return peak * ease(t / in);
        if (t < in + hold) return peak;
        return peak * ease(1 - (t - in - hold) / out);
    }

    private static float ease(float x) {
        return x * x * (3 - 2 * x);
    }

    /// The edge glow over the whole screen while the moment lasts.
    public static void render(GuiGraphicsExtractor g) {
        var c = Configs.hudConfig;
        if (kind == null || !c.bigCatchOn.get() || !c.bigCatchGlow.get()) return;
        float a = glow(System.currentTimeMillis() - at, c.bigCatchGlowOpacity.get() / 100f, c.bigCatchGlowLength.get());
        int alpha = Math.round(a * 255);
        if (alpha <= 0) {
            if (System.currentTimeMillis() - at > 60_000) kind = null;
            return;
        }
        // Candy Cane: the variant pulse's candy cane 1:1 (its look and beat, in your Variant Pulse style), coming and
        // going with the moment
        if (kind == Kind.CANDY_CANE) { VariantPulse.candy(g, System.currentTimeMillis() - at, a); return; }
        edgeGlow(g, alpha, kind.colour());
    }

    /// The edge glow over the whole screen, `alpha` (0-255) strong, in `rgb`.
    static void edgeGlow(GuiGraphicsExtractor g, int alpha, int rgb) {
        g.blit(RenderPipelines.GUI_TEXTURED, EDGE_GLOW, 0, 0, 0f, 0f, g.guiWidth(), g.guiHeight(),
                GLOW_TEX, GLOW_TEX, GLOW_TEX, GLOW_TEX, Math.max(0, Math.min(255, alpha)) << 24 | (rgb & 0xFFFFFF));
    }
}
