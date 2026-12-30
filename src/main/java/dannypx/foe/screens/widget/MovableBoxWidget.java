package dannypx.foe.screens.widget;

import dannypx.foe.type.Alignment;
import dannypx.foe.screens.element.Element;
import dannypx.foe.screens.interfaces.ScreenConstants;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class MovableBoxWidget extends AbstractWidget implements ScreenConstants {
    private final Minecraft minecraft;
    private final Callback callback;
    private final List<Alignment> alignmentList;
    private Element element;

    private double deltaX = 0;
    private double deltaY = 0;
    private int originalX;
    private int originalY;

    public MovableBoxWidget(Minecraft minecraft,
                            Element element,
                            List<Alignment> alignmentList,
                            Callback callback) {
        super(1, 1, 1, 1, element.message);
        this.minecraft = minecraft;
        this.callback = callback;
        this.alignmentList = alignmentList;
        setup(element);
    }

    private void setup(Element element) {
        this.element = element;
        // all of it: a HUD with others beside it is one box
        if (element instanceof dannypx.foe.screens.element.hud.PanelElement p) p.measureWhole();

        switch (element.alignment) {
            case LEFT, TOP_LEFT, BOTTOM_LEFT -> {
                this.setX(Math.round(minecraft.getWindow().getGuiScaledWidth() * element.xPos));
                this.originalX = this.getX();
            }
            case RIGHT, BOTTOM_RIGHT, TOP_RIGHT -> {
                this.setX(minecraft.getWindow().getGuiScaledWidth()
                        - Math.round(minecraft.getWindow().getGuiScaledWidth() * element.xPos));
                this.originalX = minecraft.getWindow().getGuiScaledWidth() - this.getX();
                this.setX(this.getX() - element.width);
            }
            case TOP, BOTTOM -> {
                this.setX(Math.round(minecraft.getWindow().getGuiScaledWidth() * element.xPos));
                this.originalX = this.getX();
                this.setX(this.getX() - (element.width / 2));
            }
        }

        switch (element.alignment) {
            case TOP_LEFT, TOP, TOP_RIGHT -> {
                this.setY(Math.round(minecraft.getWindow().getGuiScaledHeight() * element.yPos));
                this.originalY = this.getY();
            }
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> {
                this.setY(minecraft.getWindow().getGuiScaledHeight()
                        - Math.round(minecraft.getWindow().getGuiScaledHeight() * element.yPos));
                this.originalY = minecraft.getWindow().getGuiScaledHeight() - this.getY();
                this.setY(this.getY() - element.height);
            }
            case LEFT, RIGHT -> {
                this.setY(Math.round(minecraft.getWindow().getGuiScaledHeight() * element.yPos));
                this.originalY = this.getY();
                this.setY(this.getY() - (element.height / 2));
            }
        }

        this.width = element.width;
        this.height = element.height;
        keepOnScreen();
        startHere();
    }

    /// Where it starts from when it's next dragged: the place it's shown at.
    private void startHere() {
        int sw = minecraft.getWindow().getGuiScaledWidth(), sh = minecraft.getWindow().getGuiScaledHeight();
        switch (element.alignment) {
            case LEFT, TOP_LEFT, BOTTOM_LEFT -> this.originalX = getX();
            case RIGHT, BOTTOM_RIGHT, TOP_RIGHT -> this.originalX = sw - (getX() + element.width);
            case TOP, BOTTOM -> this.originalX = getX() + (element.width / 2);
        }
        switch (element.alignment) {
            case TOP_LEFT, TOP, TOP_RIGHT -> this.originalY = getY();
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> this.originalY = sh - (getY() + element.height);
            case LEFT, RIGHT -> this.originalY = getY() + (element.height / 2);
        }
    }

    /// The box always on screen, as the HUD itself is drawn (a HUD placed partly off screen, as switching HUD Style
    /// can leave one, is drawn pulled back on: its box was left off screen, where it couldn't be grabbed).
    private void keepOnScreen() {
        int sw = minecraft.getWindow().getGuiScaledWidth(), sh = minecraft.getWindow().getGuiScaledHeight();
        if (sw <= 0 || sh <= 0) return;
        this.setX(Math.max(0, Math.min(sw - Math.max(1, element.width), getX())));
        this.setY(Math.max(0, Math.min(sh - Math.max(1, element.height), getY())));
    }

    /// The HUD this box moves.
    public Element element() {
        return element;
    }

    //region Which HUD is on top: the last one clicked goes over the others (in the mover and on screen)
    private static final java.util.Map<String, Long> RAISED = new java.util.HashMap<>();
    private static long raiseCount = 0;
    /// While set, the screen draws the boxes itself, in order ({@link #drawNow}); their usual drawing is skipped.
    public static boolean deferred = false;

    public static String keyOf(Element e) {
        return e.getClass().getName() + "|" + (e.message == null ? "" : e.message.getString());
    }

    /// When this HUD was last clicked in the mover (0: never): later ones are drawn over earlier ones.
    public static long raisedOf(Element e) {
        return RAISED.getOrDefault(keyOf(e), 0L);
    }

    public long raised() {
        return raisedOf(element);
    }

    public void raise() {
        RAISED.put(keyOf(element), ++raiseCount);
    }

    /// The box and its HUD, on a layer of their own over everything drawn before (so no part of one goes under another
    /// and part over).
    public void drawNow(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float delta) {
        guiGraphics.nextStratum();
        draw(guiGraphics, mouseX, mouseY);
    }
    //endregion

    @Override
    protected void extractWidgetRenderState(@NotNull GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float delta) {
        if (deferred) return;
        draw(guiGraphics, mouseX, mouseY);
    }

    /// Picked (clicked last): outlined.
    public boolean picked = false;

    private void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int[] f = frame();
        if (active && (picked || this.isHovered())) {
            g.outline(f[0] - 3, f[1] - 3, f[2] + 6, f[3] + 6, picked ? 0xFF3FA9F5 : 0x99FFFFFF);
        }
        long before = System.nanoTime();
        this.element.render(g);
        follow(before);
        // what it lines up with, while it's dragged
        if (guideX >= 0) g.fill(guideX, 0, guideX + 1, minecraft.getWindow().getGuiScaledHeight(), 0xC07CC8FF);
        if (guideY >= 0) g.fill(0, guideY, minecraft.getWindow().getGuiScaledWidth(), guideY + 1, 0xC07CC8FF);
    }

    /// Its text changed length, or a HUD beside it came or went: the box is what was just drawn.
    private void follow(long since) {
        if (element.width <= 0) return;
        if (!(element instanceof dannypx.foe.screens.element.hud.PanelElement p)) {
            // the FOE-R boxes and the popups: as big as they were just drawn, from the edge they're held by
            if (element.width == getWidth() && element.height == getHeight()) return;
            int dw = getWidth() - element.width, dh = getHeight() - element.height;
            switch (element.alignment) {
                case RIGHT, TOP_RIGHT, BOTTOM_RIGHT -> setX(getX() + dw);
                case TOP, BOTTOM, CENTER -> setX(getX() + getWidth() / 2 - element.width / 2);
                default -> { }
            }
            switch (element.alignment) {
                case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> setY(getY() + dh);
                case LEFT, RIGHT, CENTER -> setY(getY() + getHeight() / 2 - element.height / 2);
                default -> { }
            }
            this.width = element.width;
            this.height = element.height;
            if (deltaX == 0 && deltaY == 0) startHere();
            return;
        }
        // (drawn just now: a place from before, or from the other HUD Style, would put the box back there)
        Long at = dannypx.foe.screens.element.hud.PanelElement.COPY_DRAWN_AT.get(p.lookId());
        if (at == null || at - since < 0) return;
        int[] r = dannypx.foe.screens.element.hud.PanelElement.COPY_DRAWN.get(p.lookId());
        if (r == null || r[0] == getX() && r[1] == getY() && r[2] == getWidth() && r[3] == getHeight()) return;
        setX(r[0]);
        setY(r[1]);
        this.width = r[2];
        this.height = r[3];
        if (deltaX == 0 && deltaY == 0) startHere();
    }

    /// The box as you see it (x, y, width, height): a HUD has some empty room round its border.
    public int[] frame() {
        int in = element instanceof dannypx.foe.screens.element.hud.PanelElement p ? p.frameInset() : 0;
        if (getWidth() <= 2 * in || getHeight() <= 2 * in) in = 0;
        return new int[]{getX() + in, getY() + in, getWidth() - 2 * in, getHeight() - 2 * in};
    }

    /// The corners and sides it can stay put by.
    public List<Alignment> anchors() {
        return alignmentList;
    }

    /// Its settings.
    public void openConfig() {
        callback.onConfig();
    }

    /// Set while a box is moved by the keys or the panel, not dropped with the mouse (never onto another HUD).
    public static boolean placing = false;

    /// Puts it with its top left here, staying put by `a` from now on.
    public void placeAt(int left, int top, Alignment a) {
        float sw = minecraft.getWindow().getGuiScaledWidth(), sh = minecraft.getWindow().getGuiScaledHeight();
        left = Math.round(Math.max(0, Math.min(sw - element.width, left)));
        top = Math.round(Math.max(0, Math.min(sh - element.height, top)));
        element.alignment = a;
        element.setXPercent(switch (a) {
            case TOP_RIGHT, RIGHT, BOTTOM_RIGHT -> (sw - (left + element.width)) / sw;
            case TOP, BOTTOM, CENTER -> Math.abs(left + element.width / 2f - sw / 2) <= 1 ? 0.5f : (left + element.width / 2) / sw;   // (just on the middle)
            default -> left / sw;
        });
        element.setYPercent(switch (a) {
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> (sh - (top + element.height)) / sh;
            case LEFT, RIGHT, CENTER -> (top + element.height / 2) / sh;
            default -> top / sh;
        });
        setup(element);
        placing = true;
        try {
            callback.onReleaseExact(element.xPos, element.yPos, element.alignment);
        } finally {
            placing = false;
        }
    }

    /// The other boxes' frames to line up with (null: don't).
    public java.util.function.Supplier<List<int[]>> others;
    private int guideX = -1, guideY = -1;

    /// How far to move so one of `mine` meets one of `theirs`: {the move, where they meet}, or null when none is near.
    static int[] meet(int[] mine, int[] theirs, int[] best) {
        for (int m : mine) for (int t : theirs) if (Math.abs(t - m) <= SNAP_PX && (best == null || Math.abs(t - m) < Math.abs(best[0]))) best = new int[]{t - m, t};
        return best;
    }

    private void lineUp() {
        guideX = snappedX ? minecraft.getWindow().getGuiScaledWidth() / 2 : -1;
        guideY = snappedY ? minecraft.getWindow().getGuiScaledHeight() / 2 : -1;
        if (others == null) return;
        int[] f = frame(), x = null, y = null;
        for (int[] o : others.get()) {
            x = meet(new int[]{f[0], f[0] + f[2]}, new int[]{o[0], o[0] + o[2]}, x);
            y = meet(new int[]{f[1], f[1] + f[3]}, new int[]{o[1], o[1] + o[3]}, y);
        }
        float sw = minecraft.getWindow().getGuiScaledWidth(), sh = minecraft.getWindow().getGuiScaledHeight();
        if (x != null && !snappedX && getX() + x[0] >= 0 && getX() + x[0] + getWidth() <= sw) {
            setX(getX() + x[0]);
            element.setXPercent(element.xPos + (switch (element.alignment) { case RIGHT, TOP_RIGHT, BOTTOM_RIGHT -> -x[0]; default -> x[0]; }) / sw);
            guideX = x[1];
        }
        if (y != null && !snappedY && getY() + y[0] >= 0 && getY() + y[0] + getHeight() <= sh) {
            setY(getY() + y[0]);
            element.setYPercent(element.yPos + (switch (element.alignment) { case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> -y[0]; default -> y[0]; }) / sh);
            guideY = y[1];
        }
    }

    @Override
    protected void updateWidgetNarration(@NotNull NarrationElementOutput narrationElementOutput) {}

    @Override
    public boolean mouseClicked(MouseButtonEvent mouseButtonEvent, boolean doubled) {
        if (!this.isActive()) {
            return false;
        } else {
            boolean bl2 = this.isMouseOver(mouseButtonEvent.x(), mouseButtonEvent.y());
            if (bl2) {
                this.playDownSound(Minecraft.getInstance().getSoundManager());
                this.onClick(mouseButtonEvent, doubled);
                return true;
            }

            return false;
        }
    }

    @Override
    public void onClick(@NotNull MouseButtonEvent click, boolean doubled) {
        if (this.active && this.visible && this.isMouseOver(click.x(), click.y())) {
            if (click.button() == 1) {
                this.playDownSound(Minecraft.getInstance().getSoundManager());
            } else if (click.button() == 2) {
                callback.onConfig();
            }
        }
    }

    @Override
    protected void onDrag(@NotNull MouseButtonEvent mouseButtonEvent, double deltaX, double deltaY) {
        super.onDrag(mouseButtonEvent, deltaX, deltaY);
        int currentWidth = minecraft.getWindow().getGuiScaledWidth();
        int currentHeight = minecraft.getWindow().getGuiScaledHeight();

        switch (element.alignment) {
            case LEFT, TOP, BOTTOM, TOP_LEFT, BOTTOM_LEFT-> this.deltaX += deltaX;
            case RIGHT, BOTTOM_RIGHT, TOP_RIGHT-> this.deltaX -= deltaX;
        }
        switch (element.alignment) {
            case TOP_LEFT, TOP, TOP_RIGHT, LEFT, RIGHT -> this.deltaY += deltaY;
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> this.deltaY -= deltaY;
        }

        // to the pixel (whole percents made it jump, and nothing could sit exactly in the middle)
        float fx = Math.clamp((float) ((originalX + this.deltaX) / currentWidth), 0f, 1f);
        float fy = Math.clamp((float) ((originalY + this.deltaY) / currentHeight), 0f, 1f);
        // near the middle of the screen it snaps there: the box's own middle on the screen's
        snappedX = false;
        snappedY = false;
        float midX = switch (element.alignment) {
            case TOP, BOTTOM -> 0.5f;
            default -> (currentWidth / 2f - element.width / 2f) / currentWidth;
        };
        float midY = switch (element.alignment) {
            case LEFT, RIGHT -> 0.5f;
            default -> (currentHeight / 2f - element.height / 2f) / currentHeight;
        };
        if (others != null && Math.abs(fx - midX) * currentWidth <= SNAP_PX) { fx = midX; snappedX = true; }
        if (others != null && Math.abs(fy - midY) * currentHeight <= SNAP_PX) { fy = midY; snappedY = true; }

        element.setXPercent(fx);
        element.setYPercent(fy);

        switch (element.alignment) {
            case LEFT, TOP_LEFT, BOTTOM_LEFT -> this.setX(Math.round(minecraft.getWindow().getGuiScaledWidth() * element.xPos));
            case RIGHT, BOTTOM_RIGHT, TOP_RIGHT -> this.setX(minecraft.getWindow().getGuiScaledWidth()
                    - Math.round(minecraft.getWindow().getGuiScaledWidth() * element.xPos)
                    - element.width);
            case TOP, BOTTOM -> this.setX(Math.round(minecraft.getWindow().getGuiScaledWidth() * element.xPos) - (element.width / 2));
        }

        switch (element.alignment) {
            case TOP_LEFT, TOP, TOP_RIGHT -> this.setY(Math.round(minecraft.getWindow().getGuiScaledHeight() * element.yPos));
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> this.setY(minecraft.getWindow().getGuiScaledHeight()
                    - Math.round(minecraft.getWindow().getGuiScaledHeight() * element.yPos)
                    - element.height);
            case LEFT, RIGHT -> this.setY(Math.round(minecraft.getWindow().getGuiScaledHeight() * element.yPos) - (element.height / 2));
        }
        lineUp();
    }

    @Override
    public void onRelease(@NotNull MouseButtonEvent mouseButtonEvent) {
        super.onRelease(mouseButtonEvent);

        switch (element.alignment) {
            case LEFT, TOP_LEFT, BOTTOM_LEFT -> this.originalX = getX();
            case RIGHT, BOTTOM_RIGHT, TOP_RIGHT -> this.originalX = minecraft.getWindow().getGuiScaledWidth() - (getX() + element.width);
            case TOP, BOTTOM -> this.originalX = getX() + (element.width / 2);
        }

        switch (element.alignment) {
            case TOP_LEFT, TOP, TOP_RIGHT -> this.originalY = getY();
            case BOTTOM_LEFT, BOTTOM, BOTTOM_RIGHT -> this.originalY = minecraft.getWindow().getGuiScaledHeight() - (getY() + element.height);
            case LEFT, RIGHT -> this.originalY = getY() + (element.height / 2);
        }

        this.deltaX = 0;
        this.deltaY = 0;
        this.snappedX = false;
        this.snappedY = false;
        this.guideX = -1;
        this.guideY = -1;

        // (only a click: nothing moved, nothing to save, and never dropped onto the HUD under it)
        if (!still) this.callback.onReleaseExact(element.xPos, element.yPos, element.alignment);
    }

    /// Set when it was only clicked, not dragged.
    public boolean still = false;

    /// The box sits on the screen's middle line across or down (snapped there while dragging): a guide line shows.
    public boolean snappedX = false, snappedY = false;
    /// How close (GUI pixels) to the middle a box snaps onto it.
    static final int SNAP_PX = 3;

    public interface Callback {
        void onRelease(int xPercent, int yPercent, Alignment alignment);
        void onConfig();

        /// The exact place (0-1 of the screen); by default its whole percents go to {@link #onRelease}.
        default void onReleaseExact(float x, float y, Alignment alignment) {
            onRelease(Math.round(x * 100f), Math.round(y * 100f), alignment);
        }
    }
}
