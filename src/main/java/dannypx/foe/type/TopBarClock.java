package dannypx.foe.type;

/// The real time on the top bar: your computer's, the server's (Eastern time, as its events go by), or both.
public enum TopBarClock implements me.fzzyhmstrs.fzzy_config.util.EnumTranslatable {
    MINE("Your time"),
    SERVER("Server time"),
    BOTH("Both");

    private final String displayName;

    TopBarClock(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    @Override
    public String prefix() {
        return "fishonmcextras.top_bar_clock";
    }

    @Override
    public String toString() {
        return displayName;
    }
}
