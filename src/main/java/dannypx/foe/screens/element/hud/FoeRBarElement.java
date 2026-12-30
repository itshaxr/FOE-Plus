package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.screens.element.Element;
import dannypx.foe.type.Alignment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The FOE-R bottom bar (the hotbar) in Move HUD Elements: drag it anywhere, scroll over it to size it. Until it's moved
 * it sits in the middle of the bottom of the screen. (In game {@link FoeRHotbar} draws it there.)
 */
public class FoeRBarElement extends Element {
    public FoeRBarElement() {
        super(FoeRHotbar.BAR_W, FoeRHotbar.BAR_H, 0f, 0f, Alignment.TOP_LEFT, Component.literal("Bottom bar"), true);
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float[] at = FoeRHotbar.barPlace(w, h);
        xPos = Math.max(0f, at[0] / w);
        yPos = Math.max(0f, at[1] / h);
    }

    /// Saves where it was dropped (its top-left, % of the screen).
    public void save() {
        var cfg = Configs.hudConfig;
        cfg.foeRHotbarX.accept(Math.min(100f, xPos * 100f));
        cfg.foeRHotbarY.accept(Math.min(100f, yPos * 100f));
        cfg.save();
    }

    @Override
    public void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        float w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float s = FoeRHotbar.barScale();
        width = Math.round(FoeRHotbar.BAR_W * s);
        height = Math.round(FoeRHotbar.BAR_H * s);
        g.pose().pushMatrix();
        g.pose().translate(Math.round(xPos * w), Math.round(yPos * h));
        g.pose().scale(s, s);
        FoeRHotbar.drawBarAt(g);
        g.pose().popMatrix();
    }
}
