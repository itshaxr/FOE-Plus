package dannypx.foe.screens.element.hud;

import dannypx.foe.handler.logic.LoadingHandler;
import dannypx.foe.handler.logic.NotifierHandler;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.config.Configs;
import dannypx.foe.screens.element.Element;
import dannypx.foe.screens.element.NotificationElement;
import dannypx.foe.screens.interfaces.ScreenConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public class NotifierElement extends Element implements ScreenConstants {
    //region Fields
    private final List<NotificationElement> notificationElements = new ArrayList<>();

    private static final int WIDTH = 200;
    //endregion

    public NotifierElement() {
        super(WIDTH,
                50,
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.notifierElementXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.notifierElementYPosition),
                Configs.hudConfig.notifierElementAlignment.get(),
                Component.literal("Notifications"),
                false);
    }

    public NotifierElement(boolean isCopy) {
        super(WIDTH,
                50,
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.notifierElementXPosition),
                dannypx.foe.helper.HudFine.get(Configs.hudConfig.notifierElementYPosition),
                Configs.hudConfig.notifierElementAlignment.get(),
                Component.literal("Notifications"),
                isCopy);
    }

    //region Methods
    @Override
    public void render(GuiGraphicsExtractor guiGraphics) {
        int scaledWidth = (int) (Minecraft.getInstance().getWindow().getGuiScaledWidth() * (1 / dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.notifierElementScale.get())));
        int scaledHeight = (int) (Minecraft.getInstance().getWindow().getGuiScaledHeight() * (1 / dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.notifierElementScale.get())));

        guiGraphics.pose().pushMatrix();
        guiGraphics.pose().scale(dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.notifierElementScale.get()), dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.notifierElementScale.get()));
        if(LoadingHandler.instance().isLoadingDone()
                && Configs.hudConfig.showNotifierElement.get()
        ) {
            // Position
            if(!isCopy) {
                xPos = dannypx.foe.helper.HudFine.get(Configs.hudConfig.notifierElementXPosition);
                yPos = dannypx.foe.helper.HudFine.get(Configs.hudConfig.notifierElementYPosition);
                alignment = Configs.hudConfig.notifierElementAlignment.get();
                if (NotifierHandler.instance().hidesServerTitle()) Minecraft.getInstance().gui.hud.clearTitles();
            }

            int x = switch (alignment) {
                case TOP_LEFT, BOTTOM_LEFT -> Math.round(scaledWidth * xPos);
                case TOP_RIGHT, BOTTOM_RIGHT -> scaledWidth
                        - Math.round(scaledWidth * xPos);
                default -> 0;
            };

            int y = switch (alignment) {
                case TOP_LEFT, TOP_RIGHT -> Math.round(scaledHeight * yPos);
                case BOTTOM_LEFT, BOTTOM_RIGHT -> scaledHeight
                        - Math.round(scaledHeight * yPos);
                default -> 0;
            };

            Pair<Integer, Integer> dimensions = this.assembleNotificationElements();

            x = switch (alignment) {
                case TOP_RIGHT, BOTTOM_RIGHT -> x - dimensions.value1();
                default -> x;
            };

            y = switch (alignment) {
                case BOTTOM_LEFT, BOTTOM_RIGHT -> y - dimensions.value2();
                default -> y;
            };

            // always on screen, wherever it was put
            x = Math.max(0, Math.min(x, scaledWidth - dimensions.value1()));
            y = Math.max(0, Math.min(y, scaledHeight - dimensions.value2()));
            float scale = dannypx.foe.utils.HudScale.crisp(Configs.hudConfig.notifierElementScale.get());
            this.width = Math.round(dimensions.value1() * scale);
            this.height = Math.round(Math.max(0, dimensions.value2()) * scale);

            this.renderNotifications(guiGraphics, x, y);
        }
        guiGraphics.pose().popMatrix();
    }

    private void renderNotifications(GuiGraphicsExtractor guiGraphics, int x, int y) {
        AtomicInteger yTranslation = new AtomicInteger(y);
        for (NotificationElement notificationElement : notificationElements) {
            notificationElement.setX(x);
            notificationElement.setY(yTranslation.get());
            notificationElement.render(guiGraphics);

            yTranslation.addAndGet(notificationElement.height + PADDING_QUART);
        }
    }

    private Pair<Integer, Integer> assembleNotificationElements() {
        notificationElements.clear();
        // in Move HUDs: what one looks like (with none there, the box was invisible and couldn't be found)
        List<NotifierHandler.Notification> show = isCopy ? List.of(NotifierHandler.sample()) : NotifierHandler.instance().getNotifications();
        show.forEach(notification -> notificationElements.add(new NotificationElement(
                Minecraft.getInstance(),
                WIDTH,
                notification.item,
                notification.rows,
                notification.columns,
                notification.componentList
        )));

        return Pair.of(WIDTH, notificationElements.stream().mapToInt(n -> n.height).sum() + PADDING_QUART * notificationElements.size() - PADDING_QUART);
    }
    //endregion
}
