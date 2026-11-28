package dannypx.foe.type;

/// How the variant pulse moves around your screen's edges: a heartbeat glow (the default) or two streaks of light
/// chasing round the edge.
public enum PulseStyle implements me.fzzyhmstrs.fzzy_config.util.EnumTranslatable {
    HEARTBEAT("Heartbeat"),
    CHASE("Chasing light");

    private final String displayName;

    PulseStyle(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    @Override
    public String prefix() {
        return "fishonmcextras.pulse_style";
    }

    @Override
    public String toString() {
        return displayName;
    }
}
