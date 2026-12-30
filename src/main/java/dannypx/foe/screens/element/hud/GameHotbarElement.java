package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.screens.element.Element;
import dannypx.foe.type.Alignment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The game's hotbar in Move HUD Elements (foe+ HUD Style): drag it anywhere, scroll over it to size it. Until it's
 * moved it sits in the middle of the bottom of the screen. (In game {@link GameHotbar} draws it there.)
 */
public class GameHotbarElement extends Element {
    private static final Identifier HOTBAR = Identifier.withDefaultNamespace("hud/hotbar");
    private static final Identifier SELECTED = Identifier.withDefaultNamespace("hud/hotbar_selection");

    public GameHotbarElement() {
        super(GameHotbar.W, GameHotbar.H, 0f, 0f, Alignment.TOP_LEFT, Component.literal("Hotbar"), true);
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float[] at = GameHotbar.place(w, h);
        xPos = Math.max(0f, at[0] / w);
        yPos = Math.max(0f, at[1] / h);
    }

    /// Saves where it was dropped (its top-left, % of the screen).
    public void save() {
        var cfg = Configs.hudConfig;
        cfg.gameHotbarX.accept(Math.min(100f, xPos * 100f));
        cfg.gameHotbarY.accept(Math.min(100f, yPos * 100f));
        cfg.save();
    }

    @Override
    public void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        float w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float s = GameHotbar.scale();
        width = Math.round(GameHotbar.W * s);
        height = Math.round(GameHotbar.H * s);
        g.pose().pushMatrix();
        g.pose().translate(Math.round(xPos * w), Math.round(yPos * h));
        g.pose().scale(s, s);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, 0, 0, GameHotbar.W, GameHotbar.H);
        if (mc.player != null) {
            int sel = mc.player.getInventory().getSelectedSlot();
            g.blitSprite(RenderPipelines.GUI_TEXTURED, SELECTED, -1 + sel * 20, -1, 24, 23);
            for (int i = 0; i < 9; i++) {
                var st = mc.player.getInventory().getItem(i);
                if (st.isEmpty()) continue;
                g.item(st, 3 + i * 20, 3);
                g.itemDecorations(mc.font, st, 3 + i * 20, 3);
            }
        }
        g.pose().popMatrix();
    }
}
