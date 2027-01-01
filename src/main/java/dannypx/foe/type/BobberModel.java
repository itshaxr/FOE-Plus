package dannypx.foe.type;

import dannypx.foe.FishOnMCExtras;
import net.minecraft.resources.Identifier;

/// A figure in place of your 3D bobber (O → My look → Bobber Model). Off: your bobber, in your shape and colours.
public enum BobberModel implements me.fzzyhmstrs.fzzy_config.util.EnumTranslatable {
    OFF("Off", 0),
    TRALALERO("Tralalero", 1, "Free model from Sketchfab"),
    TUNG("Tung", 2, "Free model from Sketchfab"),
    PENGUIN("Penguin", 3, "Free model from Sketchfab"),
    SLEEPY("Sleepy Tov", 4, "Made by @cceddie"),
    ROCK_BUDDY("Rock Flower Buddy", 5, "Made by @keywester"),
    CAN_BLUE("Blue Can", 6, "Made by @cceddie"),
    CAN_GREEN("Green Can", 7, "Made by @cceddie");

    /// Added to a model's id where a bobber's shape is sent or shared, so FOE+ versions before models read a shape
    /// they don't know and show the bobber.
    public static final int SHARE_BASE = 100;

    private final String displayName;
    /// Sent to other FOE+ users: never change one, only add.
    private final int id;
    /// Who made it or where it's from, in words (shown under it in the Bobber screen), or null.
    private final String maker;

    BobberModel(String displayName, int id) {
        this(displayName, id, null);
    }

    BobberModel(String displayName, int id, String maker) {
        this.displayName = displayName;
        this.id = id;
        this.maker = maker;
    }

    public String maker() {
        return maker;
    }

    public String displayName() {
        return displayName;
    }

    public int shareId() {
        return SHARE_BASE + id;
    }

    /// The model for a shared id; OFF for a shape's (or for one this version doesn't have).
    public static BobberModel byShareId(int shared) {
        for (BobberModel m : values()) if (m != OFF && m.shareId() == shared) return m;
        return OFF;
    }

    private String file() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public Identifier texture() {
        return Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/entity/bobber_models/" + file() + ".png");
    }

    public String meshPath() {
        return "/assets/" + FishOnMCExtras.MOD_ID + "/bobber_models/" + file() + ".txt";
    }

    @Override
    public String prefix() {
        return "fishonmcextras.bobber_model";
    }

    @Override
    public String toString() {
        return displayName;
    }
}
