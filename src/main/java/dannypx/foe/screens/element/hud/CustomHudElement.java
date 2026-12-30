package dannypx.foe.screens.element.hud;

import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.fetch.TabOverlayHandler;
import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.handler.store.CustomHudDataHandler;
import dannypx.foe.helper.GuiGraphicsHelper;
import dannypx.foe.helper.TextHelper;
import dannypx.foe.placeholder.evaluator.PlaceholderResult;
import dannypx.foe.handler.logic.PlaceholderHandler;
import dannypx.foe.type.StringStyle;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.type.tuple.Triplet;
import dannypx.foe.screens.element.Element;
import dannypx.foe.screens.interfaces.ScreenConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class CustomHudElement extends Element implements ScreenConstants {
    //region Fields
    // isCentre, isSmall, Line
    private List<Triplet<Boolean, Boolean, Component>> componentLines = new ArrayList<>();
    private Pair<Integer, Integer> contentDimensions = Pair.of(0, 0);

    private int boxWidth = 0;
    private int boxHeight = 0;

    private CustomHudDataHandler.CustomHud customHud;
    /// The one in Move HUDs: there even with nothing to say right now (its name stands in), so it can be moved.
    private final boolean moving;

    private static final Identifier BOX_TEXTURE = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/sprites/elements/sidebar_atlas.png");
    private static final int TEXTURE_WIDTH = 17;
    private static final int TEXTURE_HEIGHT = 11;
    private static final int BOX_PADDING = 5;
    private static final int MIN_WIDTH = 75;
    private static final int LINE_HEIGHT = Minecraft.getInstance().font.lineHeight + 1;
    //endregion

    public CustomHudElement(CustomHudDataHandler.CustomHud customHud, Component message) {
        this(customHud, message, false);
    }

    public CustomHudElement(CustomHudDataHandler.CustomHud customHud, Component message, boolean moving) {
        super(75,
                50,
                customHud.xAt(),
                customHud.yAt(),
                customHud.getAlignment(),
                message,
                false);
        this.customHud = customHud;
        this.moving = moving;
        // (its box in Move HUDs is as big as it is from the start)
        if (moving) measure();
    }

    //region Methods
    private float scale() {
        return dannypx.foe.utils.HudScale.crisp(customHud.getScale());
    }

    /// Reads its lines and how big they make it; false when there's nothing to show.
    private boolean measure() {
        contentDimensions = this.assembleHud();
        if (componentLines.isEmpty()) return false;
        boxWidth = contentDimensions.value1() + BOX_PADDING * 2 + PADDING * 2;
        boxHeight = contentDimensions.value2() + BOX_PADDING * 2 + PADDING_QUART * 2;
        width = Math.round(boxWidth * scale());
        height = Math.round(boxHeight * scale());
        return true;
    }

    /// The top left of a custom HUD on the screen: from where it's held, kept on the screen.
    static int[] corner(Element e) {
        int sw = Minecraft.getInstance().getWindow().getGuiScaledWidth(), sh = Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int across = Math.round(sw * e.xPos), down = Math.round(sh * e.yPos);
        int x = switch (e.alignment) {
            case TOP_RIGHT, RIGHT, BOTTOM_RIGHT -> sw - across - e.width;
            case TOP, BOTTOM, CENTER -> across - e.width / 2;
            default -> across;
        };
        int y = switch (e.alignment) {
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> sh - down - e.height;
            case LEFT, RIGHT, CENTER -> down - e.height / 2;
            default -> down;
        };
        return new int[]{Math.max(0, Math.min(x, sw - e.width)), Math.max(0, Math.min(y, sh - e.height))};
    }

    @Override
    public void render(GuiGraphicsExtractor guiGraphics) {
        if (!customHud.isShowElement()) return;
        if (!moving && !(LoadingHandler.instance().isLoadingDone() && TabOverlayHandler.instance().isInInstance())) return;
        if (!measure()) return;
        int[] at = corner(this);
        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().translate(at[0], at[1]);
        guiGraphics.pose().scale(scale(), scale());
        this.renderBox(guiGraphics, 0, 0);
        this.renderComponent(guiGraphics, 0, 0);
        guiGraphics.pose().popMatrix();
    }

    private void renderComponent(GuiGraphicsExtractor guiGraphics, int x, int y) {
        int componentX = x + PADDING + BOX_PADDING;
        int componentY = y + PADDING_QUART + BOX_PADDING;

        AtomicInteger line = new AtomicInteger(0);
        componentLines.forEach(componentParts -> {
            if(componentParts.value1()) {
                if(componentParts.value2()) {
                    GuiGraphicsHelper.drawString(guiGraphics, Minecraft.getInstance().font, componentParts.value3(),
                            componentX - (PADDING + BOX_PADDING) + boxWidth / 2 - TextHelper.getWidth(Minecraft.getInstance().font, componentParts.value3(), componentParts.value2()) / 2,
                            componentY + line.getAndIncrement() * LINE_HEIGHT,
                            StringStyle.SHADOW, StringStyle.MIDDLE, StringStyle.HAS_CUSTOM_FONT, StringStyle.SMALL_CAPS
                    );
                } else {
                    GuiGraphicsHelper.drawString(guiGraphics, Minecraft.getInstance().font, componentParts.value3(),
                            componentX - (PADDING + BOX_PADDING) + boxWidth / 2 - TextHelper.getWidth(Minecraft.getInstance().font, componentParts.value3(), componentParts.value2()) / 2,
                            componentY + line.getAndIncrement() * LINE_HEIGHT,
                            StringStyle.SHADOW, StringStyle.HAS_CUSTOM_FONT
                    );
                }
            } else {
                if(componentParts.value2()) {
                    GuiGraphicsHelper.drawString(guiGraphics, Minecraft.getInstance().font, componentParts.value3(),
                            componentX,
                            componentY + line.getAndIncrement() * LINE_HEIGHT,
                            StringStyle.SHADOW, StringStyle.MIDDLE, StringStyle.HAS_CUSTOM_FONT, StringStyle.SMALL_CAPS
                    );
                } else {
                    GuiGraphicsHelper.drawString(guiGraphics, Minecraft.getInstance().font, componentParts.value3(),
                            componentX,
                            componentY + line.getAndIncrement() * LINE_HEIGHT,
                            StringStyle.SHADOW, StringStyle.HAS_CUSTOM_FONT
                    );
                }
            }
        });
    }

    private void renderBox(GuiGraphicsExtractor guiGraphics, int x, int y) {
        int boxX = x;
        int boxY = y;

        int ATLAS_CORNER = 8;
        int ATLAS_BAR_WIDTH = 1;
        int ATLAS_BAR_HEIGHT = 5;
        int NIB_HEIGHT = 3;

        // Alpha Box
        if(customHud.isShowBackground()) guiGraphics.fill(
                boxX + BOX_PADDING, boxY + 1,
                boxX + this.boxWidth - BOX_PADDING, boxY + this.boxHeight - 3,
                0x7f000000
        );

        // Top Left
        if(customHud.isShowBars()) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                BOX_TEXTURE,
                boxX, boxY,
                0, NIB_HEIGHT,
                ATLAS_CORNER, ATLAS_CORNER,
                ATLAS_CORNER, ATLAS_CORNER,
                TEXTURE_WIDTH, TEXTURE_HEIGHT
        );

        // Top
        if(customHud.isShowBars())guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                BOX_TEXTURE,
                boxX + ATLAS_CORNER, boxY,
                ATLAS_CORNER, NIB_HEIGHT,
                this.boxWidth - ATLAS_CORNER * 2, ATLAS_BAR_HEIGHT,
                ATLAS_BAR_WIDTH, ATLAS_BAR_HEIGHT,
                TEXTURE_WIDTH, TEXTURE_HEIGHT
        );

        // Top Right
        if(customHud.isShowBars())guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                BOX_TEXTURE,
                boxX + this.boxWidth - ATLAS_CORNER, boxY,
                ATLAS_CORNER + ATLAS_BAR_WIDTH, NIB_HEIGHT,
                ATLAS_CORNER, ATLAS_CORNER,
                ATLAS_CORNER, ATLAS_CORNER,
                TEXTURE_WIDTH, TEXTURE_HEIGHT
        );

        // Bottom Left
        if(customHud.isShowBars())guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                BOX_TEXTURE,
                boxX, boxY + this.boxHeight - ATLAS_CORNER,
                0, 0,
                ATLAS_CORNER, ATLAS_CORNER,
                ATLAS_CORNER, ATLAS_CORNER,
                TEXTURE_WIDTH, TEXTURE_HEIGHT
        );

        // Bottom
        if(customHud.isShowBars())guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                BOX_TEXTURE,
                boxX + ATLAS_CORNER, boxY + this.boxHeight - ATLAS_CORNER + NIB_HEIGHT,
                ATLAS_CORNER, NIB_HEIGHT,
                this.boxWidth - ATLAS_CORNER * 2, ATLAS_BAR_HEIGHT,
                ATLAS_BAR_WIDTH, ATLAS_BAR_HEIGHT,
                TEXTURE_WIDTH, TEXTURE_HEIGHT
        );

        // Bottom Right
        if(customHud.isShowBars())guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                BOX_TEXTURE,
                boxX + this.boxWidth - ATLAS_CORNER, boxY + this.boxHeight - ATLAS_CORNER,
                ATLAS_CORNER + ATLAS_BAR_WIDTH, 0,
                ATLAS_CORNER, ATLAS_CORNER,
                ATLAS_CORNER, ATLAS_CORNER,
                TEXTURE_WIDTH, TEXTURE_HEIGHT
        );
    }

    private Pair<Integer, Integer> assembleHud() {
        componentLines.clear();

        AtomicBoolean hasData = new AtomicBoolean(false);

        customHud.getStringLines().forEach(componentParts -> {
            PlaceholderResult result = PlaceholderHandler.instance().resolve(componentParts.value1());

            if((result.success()[0] || !result.errors().isEmpty()) && !result.success()[1]) {
                componentLines.add(Triplet.of(componentParts.value2(), componentParts.value3(), result.text()));
                hasData.set(true);
            }
        });

        if(!hasData.get()) {
            componentLines.clear();
            if (moving) componentLines.add(Triplet.of(false, false, Component.literal(shortName(message.getString()))));
        }

        return Pair.of(
                Math.max(MIN_WIDTH, componentLines.stream()
                        .mapToInt(
                                line -> TextHelper.getWidth(Minecraft.getInstance().font, line.value3(), line.value2())
                        ).max().orElse(0)),
                LINE_HEIGHT * componentLines.size()
        );
    }

    /// Its name, with the long number a new one is given cut to its start ("Custom Hud #6e3f").
    public static String shortName(String id) {
        return id.replaceFirst("^(Custom Hud(?: Icon)? #[0-9a-f]{4})[0-9a-f]{4}-[0-9a-f-]{27}$", "$1");
    }
    //endregion
}
