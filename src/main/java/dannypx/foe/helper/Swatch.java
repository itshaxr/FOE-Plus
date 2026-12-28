package dannypx.foe.helper;

/// A colour (RGB) as a solid fill for a swatch. Pure white with full alpha is -1, which draws as black, or
/// not at all with some mods: it's drawn a hair off white instead (#FEFEFE, which looks the same).
public final class Swatch {
    private Swatch() {}

    public static int solid(int rgb) {
        int argb = 0xFF000000 | rgb;
        return argb == 0xFFFFFFFF ? 0xFFFEFEFE : argb;
    }
}
