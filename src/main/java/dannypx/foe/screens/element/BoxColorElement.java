package dannypx.foe.screens.element;

import dannypx.foe.FishOnMCExtras;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class BoxColorElement extends Element {
    //region Fields
    private final Identifier BOX_TEXTURE = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/sprites/elements/clear_box_atlas.png");
    private final Identifier BOX_SOLID_TEXTURE = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/sprites/elements/clear_box_solid_atlas.png");
    private final Identifier BOX_ALT_TEXTURE = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/sprites/elements/clear_box_alt_atlas.png");
    private final Identifier BOX_SOLID_ALT_TEXTURE = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/sprites/elements/clear_box_solid_alt_atlas.png");

    private final boolean isSolid;
    private final boolean isAlt;
    private int x;
    private int y;
    private final int color;

    private final boolean showTop;
    private final boolean showRight;
    private final boolean showBottom;
    private final boolean showLeft;
    //endregion

    public BoxColorElement(int x, int y, int width, int height, boolean isSolid, boolean isAlt, int color) {
        super(width,
                height,
                x,
                y,
                null,
                Component.literal("Box Element"),
                false);
        this.isSolid = isSolid;
        this.isAlt = isAlt;
        this.x = x;
        this.y = y;
        this.color = color;
        this.showTop = true;
        this.showRight = true;
        this.showBottom = true;
        this.showLeft = true;
    }

    public BoxColorElement(int x, int y, int width, int height, boolean isSolid, boolean isAlt, int color, boolean showTop, boolean showRight, boolean showBottom, boolean showLeft) {
        super(width,
                height,
                x,
                y,
                null,
                Component.literal("Box Element"),
                false);
        this.isSolid = isSolid;
        this.isAlt = isAlt;
        this.x = x;
        this.y = y;
        this.color = color;
        this.showTop = showTop;
        this.showRight = showRight;
        this.showBottom = showBottom;
        this.showLeft = showLeft;
    }

    //region Methods
    @Override
    public void render(GuiGraphicsExtractor guiGraphics) {
        this.renderBox(guiGraphics);
    }

    private void renderBox(GuiGraphicsExtractor guiGraphics) {
        Identifier TEXTURE = isAlt ? (isSolid ? BOX_SOLID_ALT_TEXTURE : BOX_ALT_TEXTURE) : (isSolid ? BOX_SOLID_TEXTURE : BOX_TEXTURE);

        // Top Left
        if(showTop && showLeft) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                this.x, this.y,
                0, 0,
                5, 5,
                5, 5,
                15,15,
                color
        );

        // Top
        if(showTop) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                this.x + 5, this.y,
                5, 0,
                this.width - 10, 5,
                5, 5,
                15, 15,
                color
        );

        // Top Right
        if(showTop && showRight) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                x + this.width - 5, this.y,
                10, 0,
                5, 5,
                5, 5,
                15, 15,
                color
        );

        // Centre Left
        if(showLeft) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                this.x, this.y + 5,
                0, 5,
                5, this.height - 10,
                5, 5,
                15,15,
                color
        );

        // Centre
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                this.x + 5, this.y + 5,
                5, 5,
                this.width - 10, this.height - 10,
                5, 5,
                15, 15,
                color
        );

        // Centre Right
        if(showRight) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                x + this.width - 5, this.y + 5,
                10, 5,
                5, this.height - 10,
                5, 5,
                15, 15,
                color
        );

        // Bottom Left
        if(showLeft && showBottom) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                this.x, y + this.height - 5,
                0, 10,
                5, 5,
                5, 5,
                15,15,
                color
        );

        // Bottom
        if(showBottom) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                this.x + 5, y + this.height - 5,
                5, 10,
                this.width - 10, 5,
                5, 5,
                15, 15,
                color
        );

        // Bottom Right
        if(showBottom && showRight) guiGraphics.blit(RenderPipelines.GUI_TEXTURED,
                TEXTURE,
                x + this.width - 5, y + this.height - 5,
                10, 10,
                5, 5,
                5, 5,
                15, 15,
                color
        );
    }

    @Override
    public void setPosition(int x, int y) {
        this.x = x;
        this.y = y;
    }

    @Override
    public void setSize(int width, int height) {
        super.setSize(width, height);
        this.width = width;
        this.height = height;
    }
    //endregion
}
