package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.type.BobberStyle;
import dannypx.foe.type.CustomBobber;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Pick your 3D bobber's colours: a grid of presets like the + Colour menu, each with a little
 * bobber swatch, and a bigger preview of the one you have on.
 */
public class BobberScreen extends Screen {
    private static final int MAX_COLUMNS = 6;
    private static final int BUTTON_W = 106;
    private static final int BUTTON_H = 20;
    private static final int GAP = 4;
    private static final int SWATCH = 10;
    /// Preview bobber: body size and pixel size of one texture pixel.
    private static final int PREVIEW_PX = 6;

    private final Screen parent;
    private final List<Option> options = new ArrayList<>();
    private int gridTop, gridBottom;

    private record Option(BobberStyle style, Button button) {}

    public BobberScreen(Screen parent) {
        super(Component.literal("Bobber"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        options.clear();
        BobberStyle[] all = BobberStyle.values();
        // as many columns as fit (up to six), and as many rows as fit: the rest on further pages
        int COLUMNS = Math.max(2, Math.min(MAX_COLUMNS, (width - 20 + GAP) / (BUTTON_W + GAP)));
        int previewH = PREVIEW_PX * 6 + 18;
        int rowsFit = Math.max(2, (height - 60 - previewH - 60 + GAP) / (BUTTON_H + GAP));
        int perPage = COLUMNS * rowsFit;
        int pages = (all.length + perPage - 1) / perPage;
        if (page < 0) page = Math.max(0, java.util.Arrays.asList(all).indexOf(Configs.rendererConfig.bobberStyle.get())) / perPage;
        page = Math.max(0, Math.min(pages - 1, page));
        int from = page * perPage, to = Math.min(all.length, from + perPage);
        int rows = (to - from + COLUMNS - 1) / COLUMNS;
        int gridW = COLUMNS * BUTTON_W + (COLUMNS - 1) * GAP;
        int gap = GAP;
        int gridH = rows * BUTTON_H + (rows - 1) * gap;
        int left = (width - gridW) / 2;
        gridTop = Math.max(40, (height - gridH - previewH - 60) / 2 + 20);
        gridBottom = gridTop + gridH;
        pageLabel = pages > 1 ? "Page " + (page + 1) + " of " + pages : "";

        for (int i = from; i < to; i++) {
            BobberStyle style = all[i];
            int x = left + ((i - from) % COLUMNS) * (BUTTON_W + GAP);
            int y = gridTop + ((i - from) / COLUMNS) * (BUTTON_H + gap);
            Button button = Button.builder(Component.literal(style.displayName()), b -> pick(style))
                    .bounds(x, y, BUTTON_W, BUTTON_H).build();
            this.addRenderableWidget(button);
            options.add(new Option(style, button));
        }

        // the shape: the block, or round like a real float (every preset works on both)
        var shape = Configs.rendererConfig.bobberShape;
        this.addRenderableWidget(Button.builder(Component.literal("Shape: ").append(Component.literal(shape.get().displayName()).withStyle(ChatFormatting.AQUA)), b -> {
                    shape.accept(shape.get().next());
                    Configs.rendererConfig.save();
                    dannypx.foe.nearby_dispatcher.types.ModUserType.announceBobber();
                    rebuildWidgets();
                }).bounds(width / 2 - 154, gridBottom + previewH + 8, 100, BUTTON_H)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Classic: the block bobber. Round: a round float, like a real one. Your colours work on both"))).build());
        // your bobber as a code for friends, and a friend's put in
        this.addRenderableWidget(Button.builder(Component.literal("Copy code"), b -> {
                    minecraft.keyboardHandler.setClipboard(CustomBobber.shareCode());
                    shareNote = "Copied: paste it to a friend";
                    shareNoteOk = true;
                    shareNoteAt = System.currentTimeMillis();
                }).bounds(width - 86, 6, 80, BUTTON_H)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Your bobber, its shape and colours, as a code to share"))).build());
        this.addRenderableWidget(Button.builder(Component.literal("Paste code"), b -> {
                    String why = CustomBobber.useShareCode(minecraft.keyboardHandler.getClipboard());
                    shareNote = why == null ? "Bobber put in from the code" : why;
                    shareNoteOk = why == null;
                    shareNoteAt = System.currentTimeMillis();
                    if (why == null) rebuildWidgets();
                }).bounds(width - 86, 6 + BUTTON_H + 4, 80, BUTTON_H)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Use a friend's bobber code (copy it first)"))).build());

        // recolour the one you have on, in the same editor as Custom
        BobberStyle on = Configs.rendererConfig.bobberStyle.get();
        Button recolour = Button.builder(Component.literal("Recolour"), b -> minecraft.setScreen(new CustomBobberScreen(this, Configs.rendererConfig.bobberStyle.get())))
                .bounds(width / 2 - 50, gridBottom + previewH + 8, 100, BUTTON_H)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(CustomBobber.recolourable(on)
                        ? "Your " + on.displayName() + " in your own colours"
                        : on.displayName() + " is made of blends, so it can't be recoloured"))).build();
        recolour.active = on == BobberStyle.CUSTOM || CustomBobber.recolourable(on);
        this.addRenderableWidget(recolour);
        this.addRenderableWidget(Button.builder(Component.literal("Done"), b -> this.onClose())
                .bounds(width / 2 + 54, gridBottom + previewH + 8, 100, BUTTON_H).build());
        // how big your own bobber is drawn (only you see it), under those three
        var scale = Configs.rendererConfig.bobberScale;
        this.addRenderableWidget(new net.minecraft.client.gui.components.AbstractSliderButton(width / 2 - 154, gridBottom + previewH + 8 + BUTTON_H + 4, 308, BUTTON_H,
                Component.empty(), (Math.max(SIZE_MIN, Math.min(SIZE_MAX, scale.get())) - SIZE_MIN) / (SIZE_MAX - SIZE_MIN)) {
            { updateMessage(); }
            private float size() {
                return SIZE_MIN + Math.round(value * (SIZE_MAX - SIZE_MIN) * 2) / 2f;
            }
            @Override
            protected void updateMessage() {
                float v = size();
                setMessage(Component.literal("Bobber size: ").append(Component.literal((v == (int) v ? String.valueOf((int) v) : String.valueOf(v)) + "×").withStyle(ChatFormatting.AQUA)));
            }
            @Override
            protected void applyValue() {
                scale.validateAndSet(size());
                sizeChanged = true;
            }
        }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("How big your own bobber is drawn. Only you see it; other bobbers stay their size")));
        // the pages, either side of those two
        if (pages > 1) {
            int last = pages - 1;
            this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> { page = page == 0 ? last : page - 1; rebuildWidgets(); })
                    .bounds(width / 2 - 154 - 4 - 24, gridBottom + previewH + 8, 24, BUTTON_H).build());
            this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> { page = page == last ? 0 : page + 1; rebuildWidgets(); })
                    .bounds(width / 2 + 154 + 4, gridBottom + previewH + 8, 24, BUTTON_H).build());
        }
    }

    private static final float SIZE_MIN = 1f, SIZE_MAX = 50f;
    private boolean sizeChanged;

    private static String shareNote = "";
    private static boolean shareNoteOk;
    private static long shareNoteAt;

    /// The page of designs shown (-1: the one with yours, worked out when the screen opens).
    private int page = -1;
    private String pageLabel = "";

    private void pick(BobberStyle style) {
        if (style == BobberStyle.CUSTOM) { pickCustom(); return; }
        choose(style);
    }

    /// Custom: its own editor (a 3D view and a colour picker side by side).
    private void pickCustom() {
        minecraft.setScreen(new CustomBobberScreen(this, BobberStyle.CUSTOM));
    }

    /// The colour as it will show (neon toned down), so what you pick is what you and everyone else see.
    private static String tamed(String hex) {
        int c = dannypx.foe.screens.element.hud.GameXpBar.parse(hex);
        return c < 0 ? "" : String.format(java.util.Locale.ROOT, "#%06X", dannypx.foe.type.CustomBobber.tame(c));
    }

    private void choose(BobberStyle style) {
        var cfg = Configs.rendererConfig;
        cfg.bobberStyle.accept(style);
        // Picking a preset means you want the 3D bobber.
        if (!cfg.showNewFishingHook.get()) cfg.showNewFishingHook.accept(true);
        cfg.save();
        dannypx.foe.nearby_dispatcher.types.ModUserType.announceBobber();
        rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
        super.render(guiGraphics, mouseX, mouseY, delta);
        guiGraphics.drawCenteredString(font, Component.literal("ʙᴏʙʙᴇʀ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                width / 2, gridTop - 30, 0xFFFFFFFF);
        guiGraphics.drawCenteredString(font, Component.literal("Your 3D bobber's colours, for everyone with FOE+").withStyle(ChatFormatting.GRAY),
                width / 2, gridTop - 18, 0xFFFFFFFF);
        if (!pageLabel.isEmpty())
            guiGraphics.drawString(font, Component.literal(pageLabel).withStyle(ChatFormatting.DARK_GRAY), width / 2 + 154 + 4 + 28, gridBottom + 10 + PREVIEW_PX * 6 + 18 + 8 + 6, 0xFFFFFFFF, false);

        if (!shareNote.isEmpty() && System.currentTimeMillis() - shareNoteAt < 4000L)
            guiGraphics.drawString(font, Component.literal(shareNote).withStyle(shareNoteOk ? ChatFormatting.GREEN : ChatFormatting.RED),
                    width - 92 - font.width(shareNote), 12, 0xFFFFFFFF, true);
        BobberStyle current = Configs.rendererConfig.bobberStyle.get();
        boolean round = Configs.rendererConfig.bobberShape.get() == dannypx.foe.type.BobberShape.ROUND;
        for (Option option : options) {
            Button b = option.button();
            int sx = b.getX() + 5, sy = b.getY() + (b.getHeight() - SWATCH) / 2;
            if (round) {
                drawRound(guiGraphics, option.style(), sx, sy, SWATCH);
            } else {
                guiGraphics.fill(sx - 1, sy - 1, sx + SWATCH + 1, sy + SWATCH + 1, 0xFF000000);
                drawBody(guiGraphics, option.style(), sx, sy, SWATCH, SWATCH);
            }
            if (option.style() == current) {
                guiGraphics.renderOutline(b.getX() - 1, b.getY() - 1, b.getWidth() + 2, b.getHeight() + 2, 0xFFFFFFFF);
                guiGraphics.drawString(font, Component.literal("✔").withStyle(ChatFormatting.GREEN),
                        b.getX() + b.getWidth() - 12, b.getY() + (b.getHeight() - font.lineHeight) / 2 + 1, 0xFFFFFFFF, true);
            }
        }

        // Preview: the bobber as it floats, nub on top, hook below.
        int p = PREVIEW_PX;
        int body = p * 3;
        int py = gridBottom + 10;
        Component label = Component.literal("Preview: ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.literal(current.displayName()).withStyle(ChatFormatting.WHITE));
        int labelW = font.width(label);
        int totalW = labelW + 8 + body;
        int lx = (width - totalW) / 2;
        int bx = lx + labelW + 8;
        int by = py + p;
        guiGraphics.drawString(font, label, lx, by + (body - font.lineHeight) / 2 + 1, 0xFFFFFFFF, true);
        int hookColor = 0xFF2C2D35;
        guiGraphics.fill(bx + p, py, bx + 2 * p, py + p, hookColor);              // nub
        if (round) {
            drawRound(guiGraphics, current, bx, by, body);
        } else {
            guiGraphics.fill(bx - 1, by - 1, bx + body + 1, by + body + 1, 0xFF000000); // outline
            drawBody(guiGraphics, current, bx, by, body, body);
        }
        int hy = by + body;
        guiGraphics.fill(bx + p, hy, bx + 2 * p, hy + 2 * p, hookColor);          // shank
        guiGraphics.fill(bx, hy + 2 * p, bx + 2 * p, hy + 3 * p, hookColor);      // bend
        guiGraphics.fill(bx - p, hy + p, bx, hy + 2 * p, hookColor);              // point
    }

    /// The side of the bobber as it really looks in the water: its texture's front face, top row at the top.
    private static void drawBody(GuiGraphics g, BobberStyle style, int x, int y, int w, int h) {
        net.minecraft.resources.Identifier texture = style.texture();
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, 12, 12, w, h, 12, 12, 64, 36);
    }

    /// The round bobber: the same face, row by row, as wide as a ball is at that height, with a dark rim.
    private static void drawRound(GuiGraphics g, BobberStyle style, int x, int y, int size) {
        net.minecraft.resources.Identifier texture = style.texture();
        float r = size / 2f, cx = x + r;
        for (int j = -1; j <= size; j++) {
            float dy = (j + 0.5f - r) / (r + 1f);
            if (Math.abs(dy) >= 1f) continue;
            int half = Math.round((float) Math.sqrt(1f - dy * dy) * (r + 1f));
            g.fill(Math.round(cx) - half, y + j, Math.round(cx) + half, y + j + 1, 0xFF000000);
        }
        for (int j = 0; j < size; j++) {
            float dy = (j + 0.5f - r) / r;
            int half = Math.round((float) Math.sqrt(Math.max(0f, 1f - dy * dy)) * r);
            if (half <= 0) continue;
            // the face's row for this height (its top row at the top, as in the water)
            int row = 12 + Math.min(11, j * 12 / size);
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, Math.round(cx) - half, y + j, 12, row,
                    half * 2, 1, 12, 1, 64, 36);
        }
    }

    @Override
    public void removed() {
        if (sizeChanged) Configs.rendererConfig.save();
        sizeChanged = false;
        super.removed();
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
