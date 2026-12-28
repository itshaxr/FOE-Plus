package dannypx.foe.type;

/// How a fish catch is announced: FOE's floating centered text, FOE-R's notification box, or the two together.
public enum CatchPopupStyle {
    FOE("Floating"),
    BOX("Box"),
    BOTH("Both");

    private final String displayName;

    CatchPopupStyle(String displayName) {
        this.displayName = displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
