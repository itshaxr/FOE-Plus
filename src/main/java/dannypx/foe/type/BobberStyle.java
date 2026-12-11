package dannypx.foe.type;

import dannypx.foe.FishOnMCExtras;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/// The 3D bobber's colour presets, picked in O → Bobber. Each one is a texture for the same
/// model (textures/entity/fishing_hook/<name>.png, four times the model's texture size, so each face has 12 by 12
/// pixels for stripes, dots and pictures); Classic is FOE-R's original white and red. The side faces are drawn in
/// the water as they're stored: their top row at the top of the bobber.
/// {@code outer} is the top and bottom of the bobber, {@code band} the stripe round its middle and
/// {@code dot} the spot on its top and bottom faces. The textures are made from these colours.
public enum BobberStyle {
    /// Your own two colours (O → Bobber → Custom), drawn by CustomBobber; first in the list. (Any other preset can be
    /// recoloured too: O → Bobber → Recolour.)
    CUSTOM("Custom", 88, 0xFFFFFF, 0x2F6FE0, 0x2C2D35),
    CLASSIC("Classic", 0, 0xFFFFFF, 0xFF0000, 0x2C2D35),
    CHERRY("Cherry", 1, 0xE02020, 0xFFFFFF, 0x2C2D35),
    OCEAN("Ocean", 2, 0xFFFFFF, 0x2F6FE0, 0x2C2D35),
    ICE("Ice", 3, 0x9FD8FF, 0xFFFFFF, 0x2C2D35),
    LIME("Lime", 4, 0xFFFFFF, 0x3CC43C, 0x2C2D35),
    EMERALD("Emerald", 5, 0x1F8F4E, 0xF2C230, 0x2C2D35),
    MINT("Mint", 6, 0x8FF0C8, 0xFFFFFF, 0x2C2D35),
    GOLD("Gold", 7, 0xF2C230, 0xFFFFFF, 0x2C2D35),
    BEE("Bee", 8, 0xFFD21F, 0x2C2D35, 0x2C2D35),
    PUMPKIN("Pumpkin", 9, 0xFF8A1F, 0x2C2D35, 0x2C2D35),
    LAVA("Lava", 10, 0x8A1414, 0xFF8A1F, 0xFF8A1F),
    CANDY("Candy", 11, 0xFF7AC8, 0xFFFFFF, 0x2C2D35),
    ROYAL("Royal", 12, 0x8A3CE0, 0xF2C230, 0xF2C230),
    GALAXY("Galaxy", 13, 0x1B1F4D, 0xA45CFF, 0xA45CFF),
    MIDNIGHT("Midnight", 14, 0x2C2D35, 0x36D6E0, 0x36D6E0),
    SNOW("Snow", 15, 0xFFFFFF, 0xC8C8C8, 0x2C2D35),
    DIAMOND("Diamond", 16, 0xFFFFFF, 0x4FE3F0, 0x2C2D35),
    RUBY("Ruby", 17, 0xC8162C, 0xFF4A5E, 0x2C2D35),
    RED_STRIPE("Red Stripe", 18, 0xD8232A, 0xFFFFFF, 0x2C2D35),
    BLUE_STRIPE("Blue Stripe", 19, 0x2F6FE0, 0xFFFFFF, 0x2C2D35),
    GREEN_STRIPE("Green Stripe", 20, 0x2FA84A, 0xFFFFFF, 0x2C2D35),
    PURPLE_STRIPE("Purple Stripe", 21, 0x7A3CD0, 0xFFFFFF, 0x2C2D35),
    GOLD_STRIPE("Gold Stripe", 22, 0xE8A817, 0xFFFFFF, 0x2C2D35),
    RED_POLKA("Red Polka", 23, 0xD8232A, 0xFFFFFF, 0x2C2D35),
    BLUE_POLKA("Blue Polka", 24, 0x2F6FE0, 0xFFFFFF, 0x2C2D35),
    GREEN_POLKA("Green Polka", 25, 0x2FA84A, 0xFFFFFF, 0x2C2D35),
    PURPLE_POLKA("Purple Polka", 26, 0x7A3CD0, 0xFFFFFF, 0x2C2D35),
    GALAXY_SWIRL("Galaxy Swirl", 27, 0x3A1C8C, 0x9C7BFF, 0x2C2D35),
    GRADIENT("Gradient", 28, 0xFF6FC8, 0x6A2FD8, 0x2C2D35),
    SUNSET("Sunset", 29, 0x5A2A9C, 0xFF8A1F, 0x2C2D35),
    TOXIC("Toxic", 30, 0x1A1A1A, 0x7CF03A, 0x2C2D35),
    CHECKERED("Checkered", 31, 0xFFFFFF, 0x1A1A1A, 0x2C2D35),
    PIXEL("Pixel", 32, 0x0E2A30, 0x36D6C8, 0x2C2D35),
    WAVE("Wave", 33, 0xFFFFFF, 0x2F7FE0, 0x2C2D35),
    FOREST("Forest", 34, 0x2F7A3A, 0x154A20, 0x2C2D35),
    SNOWFLAKE("Snowflake", 35, 0x7FC4F0, 0xFFFFFF, 0x2C2D35),
    // pictures on every side (animals, fruit, the seasons, sky and weather, flags, blocks and ores)
    PANDA("Panda", 36, 0xF4F4F4, 0x1E1E22, 0x2C2D35),
    CALICO_CAT("Calico Cat", 37, 0xF0E6D8, 0x5A3A22, 0x2C2D35),
    FOX("Fox", 38, 0xE8732A, 0xFFF4E6, 0x2C2D35),
    FROG("Frog", 39, 0x4FB843, 0xFFFFFF, 0x2C2D35),
    DUCK("Duck", 40, 0xFFD233, 0xF28C1E, 0x2C2D35),
    PIGGY("Piggy", 41, 0xF5A6B8, 0xE07F98, 0x2C2D35),
    COW("Cow", 42, 0xF6F6F6, 0x1E1E22, 0x2C2D35),
    CHICK("Chick", 43, 0xFFFFFF, 0xE6E6E6, 0x2C2D35),
    SHEEP("Sheep", 44, 0xF2F2F2, 0xE8D6C4, 0x2C2D35),
    HUSKY("Husky", 45, 0x8A8F99, 0x8A8F99, 0x2C2D35),
    HIPPO("Hippo", 87, 0x524545, 0x624F4F, 0x2C2D35),
    LADYBUG("Ladybug", 46, 0x1E1E22, 0x1E1E22, 0x2C2D35),
    STRAWBERRY("Strawberry", 47, 0x3FAA3A, 0x3FAA3A, 0x2C2D35),
    WATERMELON("Watermelon", 48, 0x2F8F3A, 0x2F8F3A, 0x2C2D35),
    PINEAPPLE("Pineapple", 49, 0x4FAA3A, 0xC8901A, 0x2C2D35),
    ORANGE("Orange", 50, 0xF28C1E, 0xD06E10, 0x2C2D35),
    BLUEBERRY("Blueberry", 51, 0x3A5FD0, 0x24409C, 0x2C2D35),
    RED_MUSHROOM("Red Mushroom", 52, 0xD8232A, 0xD8232A, 0x2C2D35),
    STAR("Star", 53, 0x1C2A5A, 0xFFD233, 0x2C2D35),
    CRESCENT("Crescent Moon", 54, 0x1C2A5A, 0xF2F2D0, 0x2C2D35),
    SUN("Sun", 55, 0x4FA8E8, 0xFFD233, 0x2C2D35),
    FIRE("Fire", 56, 0x8A1414, 0x8A1414, 0x2C2D35),
    WATER_DROP("Water Drop", 57, 0x2F6FE0, 0x7AC4F8, 0x2C2D35),
    LEAF("Leaf", 58, 0x2E7A28, 0x3FAA3A, 0x2C2D35),
    CANDY_CANE("Candy Cane", 59, 0xFFFFFF, 0xFFFFFF, 0x2C2D35),
    SANTA_HAT("Santa Hat", 60, 0xFFFFFF, 0xFFFFFF, 0x2C2D35),
    GIFT("Gift", 61, 0xE8A817, 0xF2C230, 0x2C2D35),
    GINGERBREAD("Gingerbread", 62, 0xB86A32, 0xFFFFFF, 0x2C2D35),
    SNOWMAN("Snowman", 63, 0x1E1E22, 0x1E1E22, 0x2C2D35),
    JACK_O_LANTERN("Jack o' Lantern", 64, 0x3FAA3A, 0x2A1408, 0x2C2D35),
    GHOST("Ghost", 65, 0xFFFFFF, 0x1E1E22, 0x2C2D35),
    HEART("Heart", 66, 0xFFFFFF, 0xE02A38, 0x2C2D35),
    RAINBOW("Rainbow", 67, 0xE02A38, 0x8A3CE0, 0x2C2D35),
    PASTEL("Pastel Stripes", 68, 0x7FD0F0, 0xFFFFFF, 0x2C2D35),
    LIGHTNING("Lightning", 69, 0x1C2A5A, 0xFFD233, 0x2C2D35),
    CROWN("Crown", 70, 0x1C2A5A, 0xF2C230, 0x2C2D35),
    ANCHOR("Anchor", 71, 0x1C2A5A, 0xFFFFFF, 0x2C2D35),
    NIGHT_SKY("Night Sky", 72, 0x141A40, 0xFFFFFF, 0x2C2D35),
    BEACH("Beach", 73, 0x4FA8E8, 0xF2D98A, 0x2C2D35),
    GRASS_BLOCK("Grass Block", 74, 0x5AA83A, 0x5AA83A, 0x2C2D35),
    STONE("Stone", 75, 0x8A8A8A, 0x6E6E6E, 0x2C2D35),
    OAK_LOG("Oak Log", 76, 0xB48A4A, 0x7A5028, 0x2C2D35),
    MAGMA("Magma", 77, 0x3A1010, 0xC8321A, 0x2C2D35),
    OBSIDIAN("Obsidian", 78, 0x1A1028, 0x3A2060, 0x2C2D35),
    AMETHYST("Amethyst", 79, 0x6A3CB0, 0x8A5AD8, 0x2C2D35),
    COAL_ORE("Coal Ore", 80, 0x8A8A8A, 0x2A2A2A, 0x2C2D35),
    IRON_ORE("Iron Ore", 81, 0x8A8A8A, 0xE0B898, 0x2C2D35),
    REDSTONE_ORE("Redstone Ore", 82, 0x8A8A8A, 0xE0201A, 0x2C2D35),
    LAPIS_ORE("Lapis Ore", 83, 0x8A8A8A, 0x2A4ABF, 0x2C2D35),
    SKULL("Skull", 84, 0xE6E6DA, 0x1E1E22, 0x2C2D35),
    WEB("Spider Web", 85, 0x1E1E22, 0xE6E6E6, 0x2C2D35),
    CANDY_CORN("Candy Corn", 86, 0xFFFFFF, 0xF28C1E, 0x2C2D35);

    private final String displayName;
    /// Sent to other players. Never change or reuse one; give a new preset the next number.
    private final int id;
    private final int outer, band, dot;
    private RenderType renderType;

    BobberStyle(String displayName, int id, int outer, int band, int dot) {
        this.displayName = displayName;
        this.id = id;
        this.outer = outer;
        this.band = band;
        this.dot = dot;
    }

    /// Classic keeps FOE-R's own texture file.
    public String texturePath() {
        return this == CLASSIC ? "textures/entity/fishing_hook.png"
                : "textures/entity/fishing_hook/" + name().toLowerCase(java.util.Locale.ROOT) + ".png";
    }

    /// The texture to draw (Custom: your own colours).
    public Identifier texture() {
        return CustomBobber.texture(this, CustomBobber.own(this));
    }

    /// As you see it on your own bobber (Custom, or your recolour of it).
    public RenderType renderType() {
        return CustomBobber.renderType(this, CustomBobber.own(this));
    }

    /// As it comes.
    public RenderType baseRenderType() {
        if (renderType == null) {
            renderType = RenderTypes.entityTranslucent(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, texturePath()));
        }
        return renderType;
    }

    public String displayName() {
        return displayName;
    }

    public int outer() {
        return this == CUSTOM ? CustomBobber.ownBody() : outer;
    }

    public int band() {
        return this == CUSTOM ? CustomBobber.ownStripe() : band;
    }

    public int dot() {
        return dot;
    }

    public int id() {
        return id;
    }

    /// The preset with this id (as sent between players), or null if it's one this version
    /// doesn't have.
    public static BobberStyle byId(int id) {
        for (BobberStyle s : values()) if (s.id == id) return s;
        return null;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
