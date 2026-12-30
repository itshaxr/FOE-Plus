package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.screens.element.Element;
import dannypx.foe.type.Alignment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The equipment bar (FOE+ style: armour and rod parts) in Move HUD Elements: drag it anywhere, scroll over it to size
 * it. Until it's moved it sits in the middle above the bottom. (In game {@link EquipmentBarElement} draws it there.)
 */
public class EquipmentBarMoveElement extends Element {
    public EquipmentBarMoveElement() {
        super(EquipmentBarElement.WIDTH, EquipmentBarElement.HEIGHT, 0f, 0f, Alignment.TOP_LEFT, Component.literal("Equipment bar"), true);
        Minecraft mc = Minecraft.getInstance();
        float w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float s = EquipmentBarElement.scale();
        int[] at = EquipmentBarElement.place(s);
        xPos = Math.max(0f, at[0] * s / w);
        yPos = Math.max(0f, at[1] * s / h);
    }

    /// Saves where it was dropped (its top-left, % of the screen).
    public void save() {
        var cfg = Configs.hudConfig;
        cfg.equipmentBarX.accept(Math.min(100f, xPos * 100f));
        cfg.equipmentBarY.accept(Math.min(100f, yPos * 100f));
        cfg.save();
    }

    @Override
    public void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        float w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        float s = EquipmentBarElement.scale();
        width = Math.round(EquipmentBarElement.WIDTH * s);
        height = Math.round(EquipmentBarElement.HEIGHT * s);
        g.pose().pushMatrix();
        g.pose().translate(Math.round(xPos * w), Math.round(yPos * h));
        g.pose().scale(s, s);
        EquipmentBarElement.drawAt(g, 0, 0);
        g.pose().popMatrix();
    }
}
