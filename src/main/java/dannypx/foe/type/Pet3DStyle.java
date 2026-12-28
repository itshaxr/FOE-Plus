package dannypx.foe.type;

/// How the pets that follow players are drawn (O → My look → 3D Pets): the server's own head, that head with its ears and
/// nose standing out, or the whole animal.
public enum Pet3DStyle implements me.fzzyhmstrs.fzzy_config.util.EnumTranslatable {
    OFF("Off"),
    HEAD("3D head"),
    ANIMAL("Whole animal");

    private final String displayName;

    Pet3DStyle(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    @Override
    public String prefix() {
        return "fishonmcextras.pet_3d_style";
    }
}
