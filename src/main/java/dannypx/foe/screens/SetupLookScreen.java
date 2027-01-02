package dannypx.foe.screens;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Share Setup's "Full size": the setup's HUDs over your game, as big as they'd be. A click or Esc goes back. */
public class SetupLookScreen extends Screen {
    private final Screen back;
    private final HudPicture picture;
    private final String whose;

    SetupLookScreen(Screen back, HudPicture picture, String whose) {
        super(Component.literal(whose));
        this.back = back;
        this.picture = picture;
        this.whose = whose;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // (the game itself, as it is)
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        picture.draw(g, 0, 0, width);
        HudInk.tag(g, Component.literal(whose + ". Click anywhere to go back"), width / 2, height - 48, width);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
        onClose();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() != dannypx.foe.compat.GLFW.GLFW_KEY_ESCAPE) return super.keyPressed(e);
        onClose();
        return true;
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
