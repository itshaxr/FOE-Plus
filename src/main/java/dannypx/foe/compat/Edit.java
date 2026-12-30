package dannypx.foe.compat;

import net.minecraft.client.gui.components.EditBox;

import java.util.function.Predicate;

/** Text boxes that only take some text (numbers, a name): 26.3 took that out of the game's text box, so EditBoxMixin does it. */
public final class Edit {
    private Edit() {}

    public interface Filtered {
        void foe$filter(Predicate<String> allowed);
    }

    /// Typing, pasting or deleting that would leave the box with text this doesn't allow changes nothing.
    public static void filter(EditBox box, Predicate<String> allowed) {
        ((Filtered) box).foe$filter(allowed);
    }
}
