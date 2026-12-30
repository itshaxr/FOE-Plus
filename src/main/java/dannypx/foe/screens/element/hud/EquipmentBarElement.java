package dannypx.foe.screens.element.hud;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.InventoryHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.item.FishingRodTagObject;
import dannypx.foe.item.TagObject;
import dannypx.foe.item.ValidateItem;
import dannypx.foe.screens.element.Element;
import dannypx.foe.type.Alignment;
import dannypx.foe.type.tuple.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * FOE's equipment bar above the hotbar: armor (chestplate, leggings, boots) on the left and rod
 * parts (reel, pole, line) on the right, each in a small box underlined in its rarity colour.
 * Ported from FOECollab's EquipmentHud (AGPL-3.0); the items come from FOE-R's inventory tracking.
 */
public class EquipmentBarElement extends Element {
    private static final int BOX = 20;
    private static final int STEP = 22;

    public EquipmentBarElement() {
        super(0, 0, 0, 0, Alignment.BOTTOM, Component.literal("Equipment Bar"), false);
    }

    /// Where the bar is drawn this frame, in GUI pixels, or null when it is hidden. Reserved in the
    /// HUD layout so panels stay out of it.
    public static dannypx.foe.helper.HudLayout.Rect bounds() {
        Minecraft mc = Minecraft.getInstance();
        if (!Configs.hudConfig.showEquipmentBar.get() || mc.player == null || !LoadingHandler.instance().isLoadingDone() || mc.gui.hud.isHidden()) return null;
        if (FoeRHotbar.active()) return null;
        float scale = scale();
        int[] at = place(scale);
        return new dannypx.foe.helper.HudLayout.Rect(Math.round(at[0] * scale), Math.round(at[1] * scale),
                Math.round(WIDTH * scale), Math.round(BOX * scale));
    }

    /// Its whole width, at its own size: three armour boxes, a gap, three rod part boxes.
    public static final int WIDTH = 66 + STEP * 2 + BOX, HEIGHT = BOX + 1;

    public static float scale() {
        return dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.equipmentBarScale.get());
    }

    /// Its top-left at its own size (GUI pixels divided by its scale): where it was moved in Move HUD Elements, or
    /// in the middle above the bottom as it starts.
    static int[] place(float scale) {
        Minecraft mc = Minecraft.getInstance();
        float guiW = mc.getWindow().getGuiScaledWidth(), guiH = mc.getWindow().getGuiScaledHeight();
        float px = Configs.hudConfig.equipmentBarX.get(), py = Configs.hudConfig.equipmentBarY.get();
        if (px < 0 || py < 0) {
            int centerX = Math.round(guiW / 2f / scale);
            int top = Math.round(guiH / scale) - Configs.hudConfig.equipmentBarOffsetFromBottom.get() - BOX;
            return new int[]{centerX - 64 - 1, top};
        }
        return new int[]{Math.round(px / 100f * guiW / scale), Math.round(py / 100f * guiH / scale)};
    }

    @Override
    public void render(GuiGraphicsExtractor guiGraphics) {
        Minecraft mc = Minecraft.getInstance();
        if (!Configs.hudConfig.showEquipmentBar.get() || mc.player == null || !LoadingHandler.instance().isLoadingDone()) return;
        if (mc.gui.hud.isHidden()) return;
        // the FOE-R style's bottom bar shows the rod parts and armour itself
        if (FoeRHotbar.active()) return;
        float scale = scale();
        int[] at = place(scale);
        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().scale(scale, scale);
        drawAt(guiGraphics, at[0], at[1]);
        guiGraphics.pose().popMatrix();
    }

    /// The bar with its top-left at x, y (at its own size; for the HUD mover too).
    public static void drawAt(GuiGraphicsExtractor guiGraphics, int left, int top) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int alpha = Math.round(Configs.hudConfig.equipmentBarOpacity.get() / 100f * 255f) << 24;
        if (mc.player == null) return;

        FishingRodTagObject rod = InventoryHandler.instance().getCurrentFishingRod();
        List<TagObject> reel = rod.getReelItem();
        List<TagObject> pole = rod.getPoleItem();
        List<TagObject> line = rod.getLineItem();

        int armorLeft = left;
        drawArmor(guiGraphics, font, armorLeft, top, alpha, mc.player.getItemBySlot(EquipmentSlot.CHEST), "ᴄ");
        drawArmor(guiGraphics, font, armorLeft + STEP, top, alpha, mc.player.getItemBySlot(EquipmentSlot.LEGS), "ʟ");
        drawArmor(guiGraphics, font, armorLeft + STEP * 2, top, alpha, mc.player.getItemBySlot(EquipmentSlot.FEET), "ʙ");

        int partsLeft = left + 66;
        drawPart(guiGraphics, font, partsLeft, top, alpha, reel, "ʀ");
        drawPart(guiGraphics, font, partsLeft + STEP, top, alpha, pole, "ᴘ");
        drawPart(guiGraphics, font, partsLeft + STEP * 2, top, alpha, line, "ʟ");
    }

    private static void drawArmor(GuiGraphicsExtractor guiGraphics, Font font, int x, int y, int alpha, ItemStack stack, String placeholder) {
        String rarity = null;
        if (!stack.isEmpty()) {
            Pair<Boolean, TagObject> item = ValidateItem.isServerItem(stack, true);
            if (item.value1()) rarity = item.value2().getRarity();
        }
        drawBox(guiGraphics, font, x, y, alpha, stack, rarity, placeholder);
    }

    private static void drawPart(GuiGraphicsExtractor guiGraphics, Font font, int x, int y, int alpha, List<TagObject> part, String placeholder) {
        if (part.isEmpty()) {
            drawBox(guiGraphics, font, x, y, alpha, ItemStack.EMPTY, null, placeholder);
        } else {
            TagObject item = part.getFirst();
            drawBox(guiGraphics, font, x, y, alpha, item.getItemStack(), item.getRarity(), placeholder);
        }
    }

    private static void drawBox(GuiGraphicsExtractor guiGraphics, Font font, int x, int y, int alpha, ItemStack stack, String rarity, String placeholder) {
        guiGraphics.fill(x, y, x + BOX, y + BOX, alpha);

        int color = FoeLocations.rarityColor(rarity);
        int underline = color >= 0 ? 0xFF000000 | color : alpha | 0xFFFFFF;
        guiGraphics.fill(x, y + BOX, x + BOX, y + BOX + 1, underline);

        if (!stack.isEmpty()) {
            // rarity circles or squares, as on the hotbar
            dannypx.foe.handler.renderer.ItemRendererHandler.instance().drawRarityCircle(guiGraphics, stack, x + 2, y + 2);
            guiGraphics.item(stack, x + 2, y + 2);
            dannypx.foe.handler.renderer.ItemRendererHandler.instance().drawMaxRodPart(guiGraphics, stack, x + 2, y + 2);
        } else {
            Component text = Component.literal(placeholder).withStyle(ChatFormatting.GRAY);
            guiGraphics.text(font, text, x + BOX / 2 - font.width(text) / 2, y + BOX / 2 - font.lineHeight / 2, 0xFFFFFFFF, true);
        }
    }
}
