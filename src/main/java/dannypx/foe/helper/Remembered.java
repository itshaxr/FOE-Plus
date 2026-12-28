package dannypx.foe.helper;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * What a name comes to (a bait on the wiki's list, a location...), worked out once and kept: menus and HUDs ask for the
 * same few names every frame. Only for answers that never change while the game runs. It empties itself when it's full.
 */
public final class Remembered<V> {
    private static final int MOST = 2048;
    private static final java.util.List<Remembered<?>> ALL = new java.util.concurrent.CopyOnWriteArrayList<>();
    static {
        dannypx.foe.handler.logic.MemoryGuard.register("names", () -> ALL.stream().mapToInt(r -> r.kept.size()).sum(), () -> ALL.forEach(r -> r.kept.clear()));
    }

    private final Map<String, Optional<V>> kept = new ConcurrentHashMap<>();
    private final Function<String, V> work;

    public Remembered(Function<String, V> work) {
        this.work = work;
        ALL.add(this);
    }

    /// The answer for this name (null: there's none).
    public V get(String name) {
        Optional<V> was = kept.get(name);
        if (was == null) {
            was = Optional.ofNullable(work.apply(name));
            if (kept.size() >= MOST) kept.clear();
            kept.put(name, was);
        }
        return was.orElse(null);
    }
}
