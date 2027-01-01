package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import dannypx.foe.helper.Safe;
import dannypx.foe.helper.ShaderHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;

/**
 * Players' names (floating text that shows through walls) over water. Minecraft 1.21.11 draws them before the water, which
 * then goes over them and all but hides them. Here they're kept apart and drawn once the world is done, as later
 * versions do. With a shader pack on they stay as they were: the pack draws them itself.
 */
public final class LateNames {
    private LateNames() {}

    private static final SubmitNodeStorage LATER = new SubmitNodeStorage();
    private static final TextFeatureRenderer TEXT = new TextFeatureRenderer();
    private static final CustomFeatureRenderer BOXES = new CustomFeatureRenderer();
    private static long drawnAt = 0L;

    /// Where a see-through text goes: with the later ones, or where the game would have it.
    public static SubmitNodeCollector instead(SubmitNodeCollector usual) {
        try {
            if (!(usual instanceof SubmitNodeStorage) || !Configs.mainConfig.enableMod.get() || ShaderHelper.isShaderPackInUse()) return usual;
            // (only while the later drawing is really being done, or the names would be gone)
            return System.currentTimeMillis() - drawnAt < 1_000L ? LATER : usual;
        } catch (RuntimeException | LinkageError e) {
            return usual;
        }
    }

    /// The world is done: these on top.
    public static void draw() {
        drawnAt = System.currentTimeMillis();
        try {
            Safe.run("LateNames.draw", () -> {
                MultiBufferSource.BufferSource buffers = null;
                for (SubmitNodeCollection each : LATER.getSubmitsPerOrder().values()) {
                    if (!each.wasUsed()) continue;
                    if (buffers == null) buffers = Minecraft.getInstance().renderBuffers().bufferSource();
                    BOXES.render(each, buffers);
                    TEXT.render(each, buffers);
                    buffers.endBatch();
                }
            });
        } finally {
            LATER.clear();
            LATER.endFrame();
        }
    }
}
