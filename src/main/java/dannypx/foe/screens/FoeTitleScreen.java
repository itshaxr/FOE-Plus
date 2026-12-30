package dannypx.foe.screens;

import dannypx.foe.FishOnMCExtras;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import dannypx.foe.compat.GLFW;

import java.util.List;
import java.util.Random;

/**
 * The FOE title screen: a FishOnMC background, the logo, a "Join FishOnMC" button with the live
 * player count and ping, and the usual menu buttons. Ported from FOECollab's FoETitleScreen
 * (AGPL-3.0), rewritten for Mojang mappings. The background drifts across each picture and fades into the next; F5 moves on to the next one.
 */
public class FoeTitleScreen extends Screen {
    private static final String SERVER_ADDRESS = "play.fishonmc.net";

    private static final Identifier UNREACHABLE_TEXTURE = Identifier.withDefaultNamespace("server_list/unreachable");
    private static final Identifier PING_1_TEXTURE = Identifier.withDefaultNamespace("server_list/ping_1");
    private static final Identifier PING_2_TEXTURE = Identifier.withDefaultNamespace("server_list/ping_2");
    private static final Identifier PING_3_TEXTURE = Identifier.withDefaultNamespace("server_list/ping_3");
    private static final Identifier PING_4_TEXTURE = Identifier.withDefaultNamespace("server_list/ping_4");
    private static final Identifier PING_5_TEXTURE = Identifier.withDefaultNamespace("server_list/ping_5");
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "title/icon");
    private static final List<Identifier> BACKGROUNDS = List.of(
            Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/title/title_1.png"),
            Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/title/title_2.png"),
            Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/title/title_3.png"));

    private static final Component JOIN_SERVER = Component.literal("Join FishOnMC");
    private static final Component SINGLEPLAYER = Component.literal("Singleplayer");
    private static final Component MULTIPLAYER = Component.literal("Multiplayer");
    private static final Component MODS = Component.literal("Mods");
    private static final Component OPTIONS = Component.literal("Options");
    private static final Component QUIT = Component.literal("Quit Game");
    private static final Component COPYRIGHT = Component.translatable("title.credits");

    private static final int BUTTON_FULL_WIDTH = 180;
    private static final int BUTTON_HALF_WIDTH = 89;
    private static final int BUTTON_SPLIT = (BUTTON_FULL_WIDTH / 2) - BUTTON_HALF_WIDTH;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_LINE_HEIGHT = 4 + BUTTON_HEIGHT;

    /// The background drifts slowly across each picture, then fades into the next, like a moving panorama.
    static final long SHOW_MS = 22_000L, FADE_MS = 2_500L;
    static final float ZOOM = 1.14f;
    private static int shown = -1;
    private static long shownSince;

    /// Latest ping of play.fishonmc.net; null while the first ping is running. Shared across
    /// title screen visits so it shows straight away when you come back.
    private static volatile dannypx.foe.helper.ServerPing.Result pingResult = null;
    private static volatile long lastPing = 0L;

    public FoeTitleScreen() {
        super(Component.literal("Title Screen"));
    }

    /// Pings on a background thread at most every 30 seconds.
    private static void pingIfNeeded() {
        long now = System.currentTimeMillis();
        if (now - lastPing < 30_000L) return;
        lastPing = now;
        Thread thread = new Thread(() -> pingResult = dannypx.foe.helper.ServerPing.ping(SERVER_ADDRESS, 5000), "FOE title screen ping");
        thread.setDaemon(true);
        thread.start();
    }

    @Override
    public void tick() {
        super.tick();
        pingIfNeeded();
    }

    @Override
    protected void init() {
        if (shown < 0) { shown = new Random().nextInt(BACKGROUNDS.size()); shownSince = System.currentTimeMillis(); }

        pingIfNeeded();

        this.initButtons();
    }

    private int columnLeft() {
        return Math.max(width / 4 - BUTTON_FULL_WIDTH / 2, 40);
    }

    private int columnRightHalf() {
        return Math.max(width / 4 + BUTTON_SPLIT, 40 + BUTTON_HALF_WIDTH + BUTTON_SPLIT * 2);
    }

    private void initButtons() {
        int y = height / 2;

        this.addRenderableWidget(Button.builder(JOIN_SERVER, b -> {
            ServerData data = new ServerData("FishOnMC", SERVER_ADDRESS, ServerData.Type.OTHER);
            data.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
            ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(SERVER_ADDRESS), data, false, null);
        }).bounds(columnLeft(), y, BUTTON_FULL_WIDTH, BUTTON_HEIGHT).build());

        this.addRenderableWidget(Button.builder(SINGLEPLAYER, b -> this.minecraft.gui.setScreen(new SelectWorldScreen(this)))
                .bounds(columnLeft(), y + BUTTON_LINE_HEIGHT, BUTTON_HALF_WIDTH, BUTTON_HEIGHT).build());

        this.addRenderableWidget(Button.builder(MULTIPLAYER, b -> this.minecraft.gui.setScreen(
                        this.minecraft.options.skipMultiplayerWarning ? new JoinMultiplayerScreen(this) : new SafetyScreen(this)))
                .bounds(columnRightHalf(), y + BUTTON_LINE_HEIGHT, BUTTON_HALF_WIDTH, BUTTON_HEIGHT).build());

        Button mods = Button.builder(MODS, b -> {
                    Screen modsScreen = createModMenuScreen();
                    if (modsScreen != null) this.minecraft.gui.setScreen(modsScreen);
                })
                .bounds(columnLeft(), y + BUTTON_LINE_HEIGHT * 2, BUTTON_FULL_WIDTH, BUTTON_HEIGHT).build();
        mods.active = FabricLoader.getInstance().isModLoaded("modmenu");
        this.addRenderableWidget(mods);

        int bottomRow = (int) (y + BUTTON_LINE_HEIGHT * 3.5);
        this.addRenderableWidget(Button.builder(OPTIONS, b -> this.minecraft.gui.setScreen(new OptionsScreen(this, this.minecraft.options)))
                .bounds(columnLeft(), bottomRow, BUTTON_HALF_WIDTH, BUTTON_HEIGHT).build());

        this.addRenderableWidget(Button.builder(QUIT, b -> this.minecraft.stop())
                .bounds(columnRightHalf(), bottomRow, BUTTON_HALF_WIDTH, BUTTON_HEIGHT).build());

        int copyrightWidth = this.font.width(COPYRIGHT);
        this.addRenderableWidget(new PlainTextButton(this.width - copyrightWidth - 2, this.height - 10, copyrightWidth, 10, COPYRIGHT,
                b -> this.minecraft.gui.setScreen(new CreditsAndAttributionScreen(this)), this.font));
    }

    /// Mod Menu is optional, so open its screen by reflection instead of depending on it.
    private Screen createModMenuScreen() {
        try {
            Class<?> modsScreen = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
            return (Screen) modsScreen.getConstructor(Screen.class).newInstance(this);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return null;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(guiGraphics, mouseX, mouseY, delta);
        this.renderLogo(guiGraphics);
        this.renderServerStatus(guiGraphics);
    }

    private void renderLogo(GuiGraphicsExtractor guiGraphics) {
        if (festive()) { renderWinterLogo(guiGraphics); return; }
        int size = 512 / 4;
        guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, LOGO,
                Math.max(width / 4 - size / 2, 40 + (BUTTON_FULL_WIDTH - size) / 2), height / 2 - size, size, size);
    }

    //region Christmas (December to January 6): a winter scene behind, snow falling, and the festive logo
    private static Identifier winter(String name) {
        return Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/gui/title/winter/" + name + ".png");
    }

    private static final Identifier WINTER_BG = winter("background");
    /// The scene's own pixels (the video it's from is 2560×1440); everything below is placed in them.
    private static final int SCENE_W = 2560, SCENE_H = 1440;
    /// The bits of the scene that move, each a short loop played there and back at 10 a second: the fireplace and
    /// the two pairs of candles on the mantel.
    private record Loop(Identifier[] frames, int x, int y, int w, int h) {}
    private static Loop loop(String name, int x, int y, int w, int h) {
        Identifier[] f = new Identifier[16];
        for (int i = 0; i < f.length; i++) f[i] = winter(String.format("%s_%02d", name, i));
        return new Loop(f, x, y, w, h);
    }
    private static final List<Loop> LOOPS = List.of(
            loop("fire", 770, 720, 440, 380),
            loop("candle_l", 560, 250, 140, 230),
            loop("candle_r", 1396, 350, 120, 150));
    private static final Identifier WINDOW_MASK = winter("window_mask");
    /// The window's glass, an eighth of the scene's size (snow falls only where it's true).
    private static boolean[] glass = null;
    private static final int MASK_W = 320, MASK_H = 180, WIN_X0 = 1700, WIN_X1 = 2210, WIN_Y0 = 100, WIN_Y1 = 900;
    private static final int WINDOW_FLAKES = 110;
    private static final Identifier WINTER_LOGO = winter("logo");
    private static final Identifier[] WINTER_LIGHTS = {winter("logo_lights_0"), winter("logo_lights_1"), winter("logo_lights_2")};
    private static final int LOGO_TEX_W = 687, LOGO_TEX_H = 222;
    private static final long LIGHT_STEP_MS = 420, WINTER_SWAY_MS = 40_000L;

    /// December, and the first days of January.
    static boolean festive() {
        java.time.LocalDate d = java.time.LocalDate.now();
        return d.getMonthValue() == 12 || (d.getMonthValue() == 1 && d.getDayOfMonth() <= 6);
    }

    private static boolean[] glass() {
        if (glass != null) return glass;
        boolean[] g = new boolean[MASK_W * MASK_H];
        try {
            var res = net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(WINDOW_MASK);
            if (res.isPresent()) {
                try (var in = res.get().open(); var img = com.mojang.blaze3d.platform.NativeImage.read(in)) {
                    for (int y = 0; y < Math.min(MASK_H, img.getHeight()); y++)
                        for (int x = 0; x < Math.min(MASK_W, img.getWidth()); x++)
                            g[y * MASK_W + x] = (img.getPixel(x, y) & 0xFF) > 128;
                }
            }
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.info("Title: couldn't read the window mask: " + e);
        }
        glass = g;
        return g;
    }

    /// The winter scene, slowly panning there and back: the fire and candles flicker, and snow falls past the window.
    private void renderWinter(GuiGraphicsExtractor g) {
        long now = System.currentTimeMillis();
        float drawWidth = width, drawHeight = width * 9f / 16f;
        if (drawHeight < height) { drawHeight = height; drawWidth = height * 16f / 9f; }
        drawWidth *= ZOOM; drawHeight *= ZOOM;
        long cycle = now % (2 * WINTER_SWAY_MS);
        float t = cycle < WINTER_SWAY_MS ? cycle / (float) WINTER_SWAY_MS : 2f - cycle / (float) WINTER_SWAY_MS;
        t = t * t * (3f - 2f * t);
        float ox = (drawWidth - width) * t, oy = (drawHeight - height) * 0.5f;
        int w = Math.round(drawWidth), h = Math.round(drawHeight);
        g.pose().pushMatrix();
        g.pose().translate(-ox, -oy);
        g.blit(RenderPipelines.GUI_TEXTURED, WINTER_BG, 0, 0, 0, 0, w, h, w, h);
        float k = w / (float) SCENE_W;
        int step = (int) ((now / 100) % 30);
        int frame = step < 16 ? step : 30 - step;
        for (Loop l : LOOPS) {
            int lx = Math.round(l.x() * k), ly = Math.round(l.y() * k);
            int lw = Math.round((l.x() + l.w()) * k) - lx, lh = Math.round((l.y() + l.h()) * k) - ly;
            g.blit(RenderPipelines.GUI_TEXTURED, l.frames()[frame], lx, ly, 0, 0, lw, lh, lw, lh);
        }
        windowSnow(g, now, k);
        g.pose().popMatrix();
    }

    /// Snow falling outside the window: only drawn on its glass, never on the frame or the wall.
    private void windowSnow(GuiGraphicsExtractor g, long now, float k) {
        boolean[] mask = glass();
        double t = now / 1000.0;
        java.util.Random r = new java.util.Random(77);
        int spanY = WIN_Y1 - WIN_Y0;
        for (int i = 0; i < WINDOW_FLAKES; i++) {
            double fx = r.nextDouble(), fy = r.nextDouble(), depth = r.nextDouble(), phase = r.nextDouble() * Math.PI * 2;
            double x = WIN_X0 + fx * (WIN_X1 - WIN_X0) + Math.sin(t * (0.5 + depth) + phase) * (6 + depth * 10);
            double y = WIN_Y0 + ((fy + t * (0.05 + depth * 0.09)) % 1.0) * spanY;
            int mx = (int) (x / 8), my = (int) (y / 8);
            if (mx < 0 || my < 0 || mx >= MASK_W || my >= MASK_H || !mask[my * MASK_W + mx]) continue;
            int size = Math.max(1, Math.round((float) (3 + depth * 5) * k));
            int a = (int) (150 + depth * 100);
            int gx = Math.round((float) x * k), gy = Math.round((float) y * k);
            g.fill(gx, gy, gx + size, gy + size, Math.min(255, a) << 24 | 0xF4F8FF);
        }
    }

    /// The festive logo, as wide as the buttons, its lights chasing.
    private void renderWinterLogo(GuiGraphicsExtractor g) {
        int w = BUTTON_FULL_WIDTH + 10, h = w * LOGO_TEX_H / LOGO_TEX_W;
        int cx = Math.max(width / 4, 40 + BUTTON_FULL_WIDTH / 2);
        int x = cx - w / 2, y = height / 2 - 16 - h;
        g.blit(RenderPipelines.GUI_TEXTURED, WINTER_LOGO, x, y, 0, 0, w, h, w, h);
        long now = System.currentTimeMillis();
        g.blit(RenderPipelines.GUI_TEXTURED, WINTER_LIGHTS[(int) ((now / LIGHT_STEP_MS) % WINTER_LIGHTS.length)], x, y, 0, 0, w, h, w, h);
    }
    //endregion

    private void renderServerStatus(GuiGraphicsExtractor guiGraphics) {
        int centerX = Math.max(width / 4, 90 + 40);
        int textY = height / 2 - 11;

        dannypx.foe.helper.ServerPing.Result result = pingResult;

        Component line;
        if (result == null) {
            line = Component.literal("Pinging FishOnMC...").withStyle(ChatFormatting.GRAY);
        } else if (!result.reachable()) {
            line = Component.literal("Can't reach FishOnMC right now.").withStyle(ChatFormatting.RED);
        } else {
            line = Component.literal("There are ")
                    .append(Component.literal(String.valueOf(result.online())).withStyle(ChatFormatting.BOLD, ChatFormatting.YELLOW))
                    .append(Component.literal(" players online."));
        }
        guiGraphics.centeredText(this.font, line, centerX, textY, 0xFFFFFFFF);

        Identifier pingIcon;
        if (result == null) pingIcon = null;
        else if (!result.reachable()) pingIcon = UNREACHABLE_TEXTURE;
        else if (result.pingMs() < 50L) pingIcon = PING_5_TEXTURE;
        else if (result.pingMs() < 100L) pingIcon = PING_4_TEXTURE;
        else if (result.pingMs() < 175L) pingIcon = PING_3_TEXTURE;
        else if (result.pingMs() < 300L) pingIcon = PING_2_TEXTURE;
        else pingIcon = PING_1_TEXTURE;

        if (pingIcon != null) {
            // Inside the right end of the Join button.
            guiGraphics.blitSprite(RenderPipelines.GUI_TEXTURED, pingIcon,
                    columnLeft() + BUTTON_FULL_WIDTH - 10 - 8, height / 2 + 6, 10, 8);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float delta) {
        if (festive()) { renderWinter(guiGraphics); return; }
        long now = System.currentTimeMillis();
        if (shown < 0) { shown = 0; shownSince = now; }
        // On to the next picture once this one has had its turn (the next began fading in before it ended).
        while (now - shownSince >= SHOW_MS) {
            shown = (shown + 1) % BACKGROUNDS.size();
            shownSince += SHOW_MS - FADE_MS;
        }
        drawPicture(guiGraphics, shown, now - shownSince, 1f);
        long fadeStart = shownSince + SHOW_MS - FADE_MS;
        if (now >= fadeStart) {
            drawPicture(guiGraphics, (shown + 1) % BACKGROUNDS.size(), now - fadeStart, fade(now - fadeStart));
        }
    }

    /// One picture, covering the screen a little zoomed in, at its place in the drift.
    private void drawPicture(GuiGraphicsExtractor g, int index, long sinceMs, float alpha) {
        // Cover the screen at 16:9, cropping whichever side is too long, then zoom in so there is room to move.
        float drawWidth = width, drawHeight = width * 9f / 16f;
        if (drawHeight < height) { drawHeight = height; drawWidth = height * 16f / 9f; }
        drawWidth *= ZOOM; drawHeight *= ZOOM;
        float[] at = drift(sinceMs, index % 2 == 0);
        float ox = (drawWidth - width) * at[0], oy = (drawHeight - height) * at[1];
        int w = Math.round(drawWidth), h = Math.round(drawHeight);
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        g.pose().pushMatrix();
        g.pose().translate(-ox, -oy);
        g.blit(RenderPipelines.GUI_TEXTURED, BACKGROUNDS.get(index), 0, 0, 0, 0, w, h, w, h, (a << 24) | 0xFFFFFF);
        g.pose().popMatrix();
    }

    /// Package-private for tests: where the view is across a picture (0-1 of the room to move, x and y),
    /// `sinceMs` into its turn: across from one side to the other (rightward or leftward), easing at both ends,
    /// with a gentle rise and fall.
    static float[] drift(long sinceMs, boolean rightward) {
        float t = Math.max(0f, Math.min(1f, sinceMs / (float) SHOW_MS));
        float e = t * t * (3f - 2f * t);
        float x = rightward ? e : 1f - e;
        float y = 0.5f + 0.35f * (float) Math.sin(t * Math.PI * 2.0) * 0.5f;
        return new float[]{x, y};
    }

    /// Package-private for tests: how far the next picture has faded in (0-1), `sinceMs` into the fade.
    static float fade(long sinceMs) {
        float t = Math.max(0f, Math.min(1f, sinceMs / (float) FADE_MS));
        return t * t * (3f - 2f * t);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (super.keyPressed(event)) return true;
        if (event.key() == GLFW.GLFW_KEY_F5) {
            // On to the next picture: it starts fading in now.
            long now = System.currentTimeMillis();
            if (now - shownSince < SHOW_MS - FADE_MS) shownSince = now - (SHOW_MS - FADE_MS);
            return true;
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
