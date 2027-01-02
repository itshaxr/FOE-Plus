package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.handler.store.SetupShare;
import dannypx.foe.screens.element.Element;
import dannypx.foe.screens.element.hud.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** A whole screen of HUDs as a picture: the real ones, where they sit, as a setup has them. */
final class HudPicture {
    private static final Identifier LAKE = Identifier.fromNamespaceAndPath(dannypx.foe.FishOnMCExtras.MOD_ID, "textures/gui/title/title_3.png");

    private final SetupShare.View view;
    private List<Element> huds;
    /// One of them couldn't be drawn (a code can have anything in it): none are, rather than half a screen.
    private boolean broken = false;

    HudPicture(SetupShare.View view) {
        this.view = view;
    }

    boolean broken() { return broken; }

    /// Cypress Lake, `w` by `h`; `dim`: behind some words.
    static void lake(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean dim) {
        // (as wide or as high as it takes, its middle kept)
        float k = Math.max(w / 1920f, h / 1080f);
        int tw = Math.round(1920 * k), th = Math.round(1080 * k);
        g.blit(RenderPipelines.GUI_TEXTURED, LAKE, x, y, (tw - w) / 2f, (th - h) / 2f, w, h, tw, th);
        if (dim) g.fill(x, y, x + w, y + h, 0xC00A1624);
    }

    /// The HUDs, across `w`, with their top left at `x`, `y`.
    void draw(GuiGraphicsExtractor g, int x, int y, float w) {
        if (broken) return;
        float k = w / Minecraft.getInstance().getWindow().getGuiScaledWidth();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(k, k);
        PanelElement.few = true;
        try {
            view.run(() -> {
                if (huds == null) huds = make();
                if (TopBarElement.shown()) TopBarElement.preview(g, 1f);
                for (Element e : huds) {
                    g.nextStratum();
                    e.render(g);
                }
            });
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            broken = true;
            LoggerHandler.info("Share Setup: its HUDs can't be shown: " + e);
        } finally {
            PanelElement.few = false;
        }
        g.pose().popMatrix();
        g.nextStratum();
    }

    /// What's on that screen (asked while the setup is in place).
    private static List<Element> make() {
        var c = Configs.hudConfig;
        boolean foer = FoeRBoxes.on();
        List<Element> out = new ArrayList<>();
        for (PanelElement p : HudEditorScreen.panels()) {
            // one joined to another is drawn with that one
            String id = p.lookId(), in = HudCombine.hostOf(id), by = HudCombine.besideHost(id);
            if (in != null && HudCombine.on(in) || by != null && HudCombine.on(by)) continue;
            // (a warning only comes up now and then, and its made-up one is in the way of the rest)
            if (!id.contains("Warning")) out.add(p);
        }
        if (foer) {
            out.add(new ProfileElement(true));
            out.add(new PetElement(true));
            out.add(new LocationElement(true));
        }
        if (foer && c.showFoeRHotbar.get()) {
            out.add(new FoeRBarElement());
            if (c.foeRHotbarParts.get()) out.add(new FoeRGroupElement(false));
            if (c.foeRHotbarArmor.get()) out.add(new FoeRGroupElement(true));
        } else {
            out.add(new GameHotbarElement());
            if (c.showEquipmentBar.get()) out.add(new EquipmentBarMoveElement());
        }
        if (dannypx.foe.handler.store.HudStylePopups.fishFloats() && c.showCatchPopup.get()) out.add(new CatchPopupElement(true));
        return out;
    }
}
