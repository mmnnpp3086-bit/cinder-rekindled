package local.cinder;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import local.cindermap.MinecraftAccessor;
import local.cindermap.MouseAccessor;
import local.cindermap.WindowAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The world map of Xaero in first person ({@link StanceClient} shows the board in third person): a wooden board in both hands with a sheet of map paper on it, on which the map
 * is drawn, and a brass compass beside it. The map screen itself is untouched. It is drawn into a square texture instead
 * of the window; while it works, window and mouse look to it as if the sheet was the whole window ({@link Sheet}).
 *
 * One position on the time line only changes its direction, so pressing the key again and again neither jumps nor starts over.
 */
public final class MapBoardClient {
    private MapBoardClient() {}

    private static final String MAP = "xaero.map.gui.GuiMap";
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("cinder", "textures/misc/map_board.png");

    /** seconds to take it out and to put it away; the held items are gone at this place, the board comes up from that one */
    private static final float SECONDS = .5F, ITEMS_GONE = .35F, BOARD_FROM = .15F;
    /** height of the drawn map in screen heights, and texture pixels per pixel on the screen */
    private static final float SHEET = .74F, SHARPNESS = 2;
    /** colour of the paper, where nothing is explored yet */
    public static final float PAPER_R = 214 / 255F, PAPER_G = 190 / 255F, PAPER_B = 143 / 255F;

    /** the map screen that lies on the board, null if there is none or it is shown as usual */
    private static Screen map;
    private static boolean buttons;
    /** left the board for a screen on top of it, that draws it in its background */
    private static Screen covered;
    /** 0 put away .. 1 in front */
    private static float place;
    private static long last, heard;
    private static int unseen;
    private static RenderTarget sheet;
    private static ShaderInstance shader;
    /** from the board to the screen, of the last frame */
    private static final Matrix4f toScreen = new Matrix4f();
    private static boolean known;

    @EventBusSubscriber(modid = "cinder", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        @SubscribeEvent
        static void setup(FMLClientSetupEvent event) {
            if (ModList.get().isLoaded("punchy")) Punchy.init();
        }

        @SubscribeEvent
        static void shaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("cinder", "map_board"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), s -> shader = s);
        }
    }

    /** Its official API. */
    private static final class Punchy {
        static void init() {
            punchy.api.PunchyApi.hideLayers("cinder_map_board", (player, left) -> handsGone() ? punchy.api.PunchyApi.LAYER_ARM | punchy.api.PunchyApi.LAYER_ITEM : 0);
        }
    }

    @EventBusSubscriber(modid = "cinder", value = Dist.CLIENT)
    static final class Game {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        static void opening(ScreenEvent.Opening event) {
            Screen next = event.getNewScreen();
            if (next != null && next == map) return;
            if (waits(next)) {
                event.setCanceled(true);
                return;
            }
            boolean had = map != null;
            if (had && next != null) covered = map;
            map = isMap(next) && canHold() ? next : null;
            unseen = 0;
            if (had != (map != null)) sound(map != null);
        }

        @SubscribeEvent
        static void closing(ScreenEvent.Closing event) {
            if (event.getScreen() != map) {
                if (isMap(event.getScreen()) && !firstPerson()) sound(false);
                return;
            }
            map = null;
            sound(false);
        }

        @SubscribeEvent
        static void init(ScreenEvent.Init.Post event) {
            if (event.getScreen() == map) showButtons();
        }

        /** F1 is the key of the map for its buttons: on the board they are off until it is pressed. */
        @SubscribeEvent
        static void key(ScreenEvent.KeyPressed.Pre event) {
            if (event.getScreen() != map || event.getKeyCode() != GLFW.GLFW_KEY_F1) return;
            buttons = !buttons;
            showButtons();
            event.setCanceled(true);
        }

        @SubscribeEvent
        static void tick(ClientTickEvent.Pre event) {
            showLater();
        }

        @SubscribeEvent
        static void frame(RenderFrameEvent.Pre event) {
            MapBoardClient.frame(event.getPartialTick().getGameTimeDeltaTicks());
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        static void hands(RenderHandEvent event) {
            if (handsGone()) event.setCanceled(true);
        }

        private static final Set<ResourceLocation> COVERED = Set.of(VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.HOTBAR, VanillaGuiLayers.JUMP_METER,
                VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL,
                VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL, VanillaGuiLayers.SELECTED_ITEM_NAME);

        /** These would lie on the map. */
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        static void hud(RenderGuiLayerEvent.Pre event) {
            if (place > .5F && firstPerson() && (COVERED.contains(event.getName()) || event.getName().getNamespace().equals("irons_artifice"))) event.setCanceled(true);
        }
    }

    private static boolean isMap(Screen screen) {
        return screen != null && screen.getClass().getName().equals(MAP);
    }

    /** The board is out or on its way, for the others. */
    static boolean out() {
        return map != null || later != null || isMap(Minecraft.getInstance().screen);
    }

    /** in third person the map screen, as big as the window, opens once the player holds the board */
    private static Screen later;

    /** This screen does not open now. */
    private static boolean waits(Screen next) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean again = later != null;
        later = null;
        if (!isMap(next) || mc.screen != null || firstPerson() || player == null || !player.isAlive() || player.isSleeping() || player.isSpectator()
                || mc.getCameraEntity() != player || StanceClient.boardOut(player) || ArmorClient.busy(player) || Ai2Client.busy(player)) return false;
        // the key once more puts it away again
        if (!again) later = next;
        sound(!again);
        return true;
    }

    private static void showLater() {
        Minecraft mc = Minecraft.getInstance();
        if (later == null) return;
        if (mc.player == null || !mc.player.isAlive() || mc.screen != null) later = null;
        else if (firstPerson() || StanceClient.boardOut(mc.player)) {
            Screen screen = later;
            later = null;
            mc.setScreen(screen);
        }
    }

    /** The map is being drawn onto the sheet. */
    public static boolean drawing() {
        return Sheet.open != null;
    }

    private static boolean firstPerson() {
        return Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    private static boolean handsGone() {
        return place >= ITEMS_GONE && firstPerson();
    }

    /** Otherwise the map opens as usual. */
    private static boolean canHold() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        return shader != null && player != null && mc.level != null && firstPerson() && !mc.options.hideGui && mc.getCameraEntity() == player
                && player.isAlive() && !player.isSleeping() && !player.isSpectator() && !ArmorClient.busy(player) && !Ai2Client.busy(player);
    }

    /** Asked by the mixins of the map screen. */
    public static boolean onBoard(Screen screen) {
        return screen == map && map != null;
    }

    private static void showButtons() {
        for (var child : map.children()) if (child instanceof AbstractWidget widget) widget.visible = buttons;
    }

    private static void sound(boolean out) {
        long now = System.nanoTime();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || now - heard < 300_000_000L) return;
        heard = now;
        player.playSound(SoundEvents.BOOK_PAGE_TURN, .7F, out ? 1 : .85F);
        player.playSound(SoundEvents.WOOD_PLACE, .25F, out ? 1.3F : 1.1F);
    }

    // ---------------------------------------------------------------- time and the map texture

    private static void frame(float partial) {
        long now = System.nanoTime();
        float passed = Math.min((now - last) / 1E9F, .1F);
        last = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            Teammates.client = List.of();
            map = null;
            place = 0;
            return;
        }
        if (map != null && mc.screen != map) map = null;
        place = Mth.clamp(place + (map != null ? passed : -passed) / SECONDS, 0, 1);
        if (covered != null) {
            if (covered != map && mc.screen != null) asUsual(mc, covered);
            covered = null;
        }
        if (map == null) return;
        if (++unseen > 5) {
            // the hands are not drawn at all, e.g. asleep
            Screen screen = map;
            map = null;
            place = 0;
            asUsual(mc, screen);
            return;
        }
        draw(mc, partial);
    }

    /** The map screen as big as the window again. */
    private static void asUsual(Minecraft mc, Screen screen) {
        screen.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        for (var child : screen.children()) if (child instanceof AbstractWidget widget) widget.visible = true;
    }

    private static int sheetSize() {
        return Math.max(256, Math.round(Minecraft.getInstance().getWindow().getHeight() * SHEET * SHARPNESS));
    }

    private static void draw(Minecraft mc, float partial) {
        int size = sheetSize();
        if (sheet == null || sheet.width != size) {
            if (sheet != null) sheet.destroyBuffers();
            sheet = new TextureTarget(size, size, true, Minecraft.ON_OSX);
            sheet.setFilterMode(GL11.GL_LINEAR);
        }
        Screen screen = map;
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        try (Sheet s = new Sheet()) {
            Window window = mc.getWindow();
            int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
            if (screen.width != w || screen.height != h) {
                screen.resize(mc, w, h);
                showButtons();
            }
            sheet.setClearColor(PAPER_R, PAPER_G, PAPER_B, 1);
            sheet.clear(Minecraft.ON_OSX);
            sheet.bindWrite(true);
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, (float) (size / window.getGuiScale()), (float) (size / window.getGuiScale()), 0,
                    1000, ClientHooks.getGuiFarPlane()), VertexSorting.ORTHOGRAPHIC_Z);
            view.translation(0, 0, 10000 - ClientHooks.getGuiFarPlane());
            RenderSystem.applyModelViewMatrix();
            com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
            GuiGraphics graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            screen.renderWithTooltip(graphics, (int) s.guiX(), (int) s.guiY(), partial);
            farMates(mc, screen, graphics);
            graphics.flush();
        } finally {
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    private static final int EDGE = 17;

    /** Teammates outside the shown part of the map: their head at the edge, in their direction, with the distance. Xaero draws the others. */
    private static void farMates(Minecraft mc, Screen screen, GuiGraphics graphics) {
        if (Teammates.client.isEmpty() || mc.getConnection() == null) return;
        double x, z, scale;
        try {
            x = MapView.X.getDouble(screen);
            z = MapView.Z.getDouble(screen);
            scale = MapView.SCALE.getDouble(screen) / mc.getWindow().getGuiScale();
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        CinderTeam team = CinderTeam.of(mc.player);
        int color = team == null ? 0xFFFFFF : team.color.getColor();
        float middle = screen.width / 2F, reach = middle - EDGE;
        for (Teammates.Entry mate : Teammates.client) {
            var info = mc.getConnection().getPlayerInfo(mate.id());
            if (info == null || !mate.dimension().equals(mc.level.dimension().location())) continue;
            double dx = (mate.pos().getX() + .5 - x) * scale, dz = (mate.pos().getZ() + .5 - z) * scale, far = Math.max(Math.abs(dx), Math.abs(dz));
            if (far <= middle) continue;
            int atX = (int) (middle + dx / far * reach), atY = (int) (middle + dz / far * reach);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 300);
            graphics.fill(atX - 6, atY - 6, atX + 6, atY + 6, 0xFF000000 | color);
            net.minecraft.client.gui.components.PlayerFaceRenderer.draw(graphics, info.getSkin(), atX - 5, atY - 5, 10);
            graphics.drawCenteredString(mc.font, Math.round(Math.sqrt(mate.pos().distToCenterSqr(mc.player.position()))) + "m", atX, atY + 7, 0xFFFFFFFF);
            graphics.pose().popPose();
        }
    }

    /** What part of the world the map screen shows: its middle, and pixels per block. */
    private static final class MapView {
        private static final Field X = field("cameraX"), Z = field("cameraZ"), SCALE = field("scale");

        private static Field field(String name) {
            try {
                Field field = Class.forName(MAP).getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** While it is open, the sheet is the window: its size, the mouse on it, and what is drawn goes onto it. */
    public static final class Sheet implements AutoCloseable {
        private static Sheet open;
        private final Minecraft mc = Minecraft.getInstance();
        private final WindowAccessor window = (WindowAccessor) (Object) mc.getWindow();
        private final MouseAccessor mouse = (MouseAccessor) mc.mouseHandler;
        private final int width = mc.getWindow().getScreenWidth(), height = mc.getWindow().getScreenHeight(), pixelsX = mc.getWindow().getWidth(),
                pixelsY = mc.getWindow().getHeight(), guiWidth = mc.getWindow().getGuiScaledWidth(), guiHeight = mc.getWindow().getGuiScaledHeight();
        private final double scale = mc.getWindow().getGuiScale(), x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        private final double atX, atY;
        private final RenderTarget target = mc.getMainRenderTarget();
        private final Screen screen = mc.screen;
        private final boolean nested = open != null;

        public Sheet() {
            int size = sheet == null ? sheetSize() : sheet.width;
            if (nested) {
                atX = x;
                atY = y;
                return;
            }
            open = this;
            Vector3f at = onSheet(x / width, y / height);
            atX = at.x * size;
            atY = at.y * size;
            int gui = Math.max(1, Math.round(size / 300F));
            window.cinder$width(size);
            window.cinder$height(size);
            window.cinder$framebufferWidth(size);
            window.cinder$framebufferHeight(size);
            window.cinder$guiScale(gui);
            window.cinder$guiScaledWidth(Mth.ceil(size / (float) gui));
            window.cinder$guiScaledHeight(Mth.ceil(size / (float) gui));
            mouse.cinder$x(atX);
            mouse.cinder$y(atY);
            if (sheet != null) {
                ((MinecraftAccessor) mc).cinder$target(sheet);
                XaeroTarget.change(target, sheet);
            }
        }

        public double guiX() {
            return atX / mc.getWindow().getGuiScale();
        }

        public double guiY() {
            return atY / mc.getWindow().getGuiScale();
        }

        public boolean over() {
            return atX >= 0 && atY >= 0 && atX < mc.getWindow().getScreenWidth() && atY < mc.getWindow().getScreenHeight();
        }

        @Override
        public void close() {
            if (nested) return;
            open = null;
            window.cinder$width(width);
            window.cinder$height(height);
            window.cinder$framebufferWidth(pixelsX);
            window.cinder$framebufferHeight(pixelsY);
            window.cinder$guiScale(scale);
            window.cinder$guiScaledWidth(guiWidth);
            window.cinder$guiScaledHeight(guiHeight);
            mouse.cinder$x(x);
            mouse.cinder$y(y);
            ((MinecraftAccessor) mc).cinder$target(target);
            XaeroTarget.change(sheet, target);
            // a click opened another screen, it was made for the size of the sheet
            if (mc.screen != screen && mc.screen != null) mc.screen.resize(mc, guiWidth, guiHeight);
        }
    }

    /** Xaero's mods remember the picture they last left for one of their own, to go back to it later: that is the sheet as long as it is the window, and never after. */
    private static final class XaeroTarget {
        private static final List<Field> KEPT = new ArrayList<>();

        static {
            for (String name : new String[] {"xaero.map.graphics.ImprovedFramebuffer", "xaero.common.graphics.ImprovedFramebuffer"}) {
                try {
                    Field field = Class.forName(name).getDeclaredField("mainRenderTargetBackup");
                    field.setAccessible(true);
                    KEPT.add(field);
                } catch (ReflectiveOperationException ignored) {
                    // that mod is not there
                }
            }
        }

        static void change(RenderTarget from, RenderTarget to) {
            try {
                for (Field field : KEPT) if (field.get(null) == from) field.set(null, to);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** The map screen has a black rim of five pixels at the right and at the bottom, it stays off the paper. */
    private static float shown() {
        return 1 - 6F / (sheet == null ? sheetSize() : sheet.width);
    }

    /** What the mouse points at: 0..1 from the upper left corner of the map. Both are 0..1 on the screen before. */
    private static Vector3f onSheet(double x, double y) {
        if (!known) return new Vector3f(.5F, .5F, 0);
        Matrix4f back = new Matrix4f(toScreen).invert();
        Vector4f a = back.transform(new Vector4f((float) x * 2 - 1, 1 - (float) y * 2, -1, 1)), b = back.transform(new Vector4f((float) x * 2 - 1, 1 - (float) y * 2, 1, 1));
        a.div(a.w);
        b.div(b.w);
        float t = (MAP_Z - a.z) / (b.z - a.z);
        return new Vector3f(((Mth.lerp(t, a.x, b.x) - MAP_X) / MAP_SIZE + .5F) * shown(), (.5F - Mth.lerp(t, a.y, b.y) / MAP_SIZE) * shown(), 0);
    }

    // ---------------------------------------------------------------- first person

    /** in pixels of the texture; the middle of the board is the origin, +y is up, +z to the player */
    static final float WIDTH = 97;
    private static final float HEIGHT = 78, THICK = 3, MAP_SIZE = 64, MAP_X = 8.5F, MAP_Z = .35F, PAPER = 70, COMPASS_X = -37.5F, COMPASS_Y = 26;

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** Before both hands are drawn. */
    public static void render(PoseStack pose, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light, float partial) {
        unseen = 0;
        if (place <= 0) return;
        Matrix4f camera = new Matrix4f(RenderSystem.getModelViewMatrix()), back = new Matrix4f(camera).invert();
        // only a part of the view bobbing, the map stays readable while walking
        Matrix4f bob = new Matrix4f(camera).mul(pose.last().pose()).lerp(new Matrix4f(), .65F);

        float up = ease((place - BOARD_FROM) / (1 - BOARD_FROM)), away = 1 - up;
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        float aspect = projection.m11() / projection.m00(), high = 1 / projection.m11();
        float unit = 2 * high * SHEET / MAP_SIZE * Math.min(1, aspect / 1.3F);
        Matrix4f board = new Matrix4f().translate(-3 * unit, -1.75F * high * away, -1 + .25F * away)
                .rotateX((-4 - 62 * away) * Mth.DEG_TO_RAD).rotateZ(9 * away * Mth.DEG_TO_RAD).scale(unit);
        toScreen.set(projection).mul(bob).mul(board);
        known = true;

        pose.pushPose();
        pose.last().pose().set(back).mul(bob);
        pose.last().normal().set(new Matrix3f(pose.last().pose()));
        // the hands hold it from behind at both sides
        for (int side = -1; side <= 1; side += 2) {
            Vector3f hand = board.transformPosition(new Vector3f(side * (WIDTH / 2 + 1), -13, -THICK - 7));
            Vector3f elbow = new Vector3f(hand).add(side * .42F, -.62F, .12F);
            BackpackClient.arm(pose, buffers, player, light, hand, elbow, side);
        }
        buffers.endBatch();

        pose.mulPose(board);
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), 8), LightTexture.sky(light));
        Painter p = new Painter(pose.last(), buffers.getBuffer(RenderType.entityCutout(TEXTURE)), lit);
        board(p);
        compass(p, player.getViewYRot(partial), place);
        thumbs(new Painter(pose.last(), buffers.getBuffer(RenderType.entityCutout(player.getSkin().texture())), light), player);
        buffers.endBatch();
        if (sheet != null) map(pose.last().pose(), .82F + .18F * player.level().getMaxLocalRawBrightness(player.blockPosition()) / 15F);
        pose.popPose();

        // the held items go down before the board comes up
        float drop = ease(place / ITEMS_GONE);
        pose.last().pose().set(new Matrix4f(back).translate(0, -1.1F * drop, 0).mul(new Matrix4f(camera).mul(pose.last().pose())));
    }

    private static void map(Matrix4f pose, float bright) {
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, sheet.getColorTextureId());
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float h = MAP_SIZE / 2, u = shown(), v = 1 - u;
        b.addVertex(pose, MAP_X - h, h, MAP_Z).setUv(0, 1).setColor(bright, bright, bright, 1);
        b.addVertex(pose, MAP_X - h, -h, MAP_Z).setUv(0, v).setColor(bright, bright, bright, 1);
        b.addVertex(pose, MAP_X + h, -h, MAP_Z).setUv(u, v).setColor(bright, bright, bright, 1);
        b.addVertex(pose, MAP_X + h, h, MAP_Z).setUv(u, 1).setColor(bright, bright, bright, 1);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    // ---------------------------------------------------------------- third person

    private static final ResourceLocation SKETCH = ResourceLocation.fromNamespaceAndPath("cinder", "textures/misc/map_sketch.png");

    /** In the hands of a player, a unit is a pixel of the board. Nobody sees the map of someone else: there is a sketch on the paper that is always the same. */
    static void held(PoseStack pose, MultiBufferSource buffers, int light, float yaw, float place) {
        Painter p = new Painter(pose.last(), buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light);
        board(p);
        compass(p, yaw, place);
        new Painter(pose.last(), buffers.getBuffer(RenderType.entityCutout(SKETCH)), light, 64)
                .front(MAP_X - MAP_SIZE / 2, -MAP_SIZE / 2, MAP_SIZE, MAP_SIZE, MAP_Z + .4F, 0, 0, 64, 64);
    }

    // ---------------------------------------------------------------- the model

    private record Painter(PoseStack.Pose pose, VertexConsumer to, int light, float size) {
        Painter(PoseStack.Pose pose, VertexConsumer to, int light) {
            this(pose, to, light, 256);
        }

        void corner(float x, float y, float z, float u, float v, float shade) {
            float height = size == 256 ? 128 : size;
            // lit from above: the board looks the same in every direction, its sides are shaded by hand
            to.addVertex(pose.pose(), x, y, z).setColor(shade, shade, shade, 1).setUv(u / size, v / height).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, 1, 0);
        }

        /** faces the player */
        void front(float x, float y, float w, float h, float z, float u, float v, float uw, float vh) {
            corner(x, y + h, z, u, v, 1);
            corner(x, y, z, u, v + vh, 1);
            corner(x + w, y, z, u + uw, v + vh, 1);
            corner(x + w, y + h, z, u + uw, v, 1);
        }

        /** Four sides behind a front, for the ones that are wanted. The strip on the texture is su, sv, as long as needed. */
        void sides(float x, float y, float w, float h, float z0, float z1, float su, float sv, float sw, float sh, boolean left, boolean right, boolean top, boolean bottom) {
            float x1 = x + w, y1 = y + h, u1 = su + sw, v1 = sv + sh;
            if (left) quad(x, y1, z0, x, y, z0, x, y, z1, x, y1, z1, su, sv, u1, v1, .72F);
            if (right) quad(x1, y1, z1, x1, y, z1, x1, y, z0, x1, y1, z0, su, sv, u1, v1, .78F);
            if (top) quad(x, y1, z0, x, y1, z1, x1, y1, z1, x1, y1, z0, su, sv, u1, v1, .95F);
            if (bottom) quad(x, y, z1, x, y, z0, x1, y, z0, x1, y, z1, su, sv, u1, v1, .55F);
        }

        private void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float u, float v, float u1, float v1, float shade) {
            corner(ax, ay, az, u, v, shade);
            corner(bx, by, bz, u, v1, shade);
            corner(cx, cy, cz, u1, v1, shade);
            corner(dx, dy, dz, u1, v, shade);
        }

        void brass(float x, float y, float w, float h, float z0, float z1) {
            front(x, y, w, h, z1, 172, 0, Math.min(18, w), Math.min(18, h));
            sides(x, y, w, h, z0, z1, 178, 4, 6, 2, true, true, true, true);
        }
    }

    private static void board(Painter p) {
        float x = -WIDTH / 2, y = -HEIGHT / 2;
        p.front(x, y, WIDTH, HEIGHT, 0, 0, 0, WIDTH, HEIGHT);
        p.sides(x, y, WIDTH, HEIGHT, -THICK, 0, 0, 80, WIDTH, THICK, true, true, true, true);
        // the back, seen while it swings up
        p.quad(-x, -y, -THICK, -x, y, -THICK, x, y, -THICK, x, -y, -THICK, 0, 0, WIDTH, HEIGHT, .7F);
        p.front(MAP_X - PAPER / 2, -PAPER / 2, PAPER, PAPER, .2F, 100, 0, PAPER, PAPER);
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sy = -1; sy <= 1; sy += 2) {
                // corner fittings around the edge, and a nail through each corner of the paper
                float cx = sx < 0 ? x - .4F : -x + .4F, cy = sy < 0 ? y - .4F : -y + .4F;
                p.brass(sx < 0 ? cx : cx - 9, sy < 0 ? cy : cy - 2.5F, 9, 2.5F, -THICK - .4F, .8F);
                p.brass(sx < 0 ? cx : cx - 2.5F, sy < 0 ? cy : cy - 9, 2.5F, 9, -THICK - .4F, .81F);
                p.brass(MAP_X + sx * 33.7F - .9F, sy * 33.7F - .9F, 1.8F, 1.8F, 0, 1.1F);
            }
    }

    private static boolean ring(int x, int y) {
        float d = (x + .5F) * (x + .5F) + (y + .5F) * (y + .5F);
        return d <= 66 && d > 31;
    }

    private static void compass(Painter p, float yaw, float place) {
        // two lugs with a screw, the ring, the dial
        for (int s = -1; s <= 1; s += 2) {
            p.brass(COMPASS_X - 1.5F, COMPASS_Y + s * 9 - 1.5F, 3, 3, 0, 1);
            p.front(COMPASS_X - .5F, COMPASS_Y + s * 9.2F - .5F, 1, 1, 1.05F, 226, 0, 1, 1);
        }
        for (int x = -9; x < 9; x++)
            for (int y = -9; y < 9; y++) {
                if (!ring(x, y)) continue;
                float px = COMPASS_X + x, py = COMPASS_Y + y;
                p.front(px, py, 1, 1, 2.6F, 172 + x + 9, 8 - y, 1, 1);
                p.sides(px, py, 1, 1, 0, 2.6F, 180, 8, 1, 1, !ring(x - 1, y), !ring(x + 1, y), !ring(x, y + 1), !ring(x, y - 1));
            }
        p.front(COMPASS_X - 6, COMPASS_Y - 6, 12, 12, .9F, 192, 0, 12, 12);
        // the needle shows where north is; it swings while the board is moved
        float angle = -(180 - yaw) + 45 * Mth.sin(place * 11) * (1 - place), cos = Mth.cos(angle * Mth.DEG_TO_RAD), sin = Mth.sin(angle * Mth.DEG_TO_RAD);
        needle(p, cos, sin, 5.2F, 210);
        needle(p, cos, sin, -5.2F, 218);
        p.brass(COMPASS_X - .7F, COMPASS_Y - .7F, 1.4F, 1.4F, 1, 2.3F);
    }

    /** A half of it: a light and a dark side that meet at the tip. */
    private static void needle(Painter p, float cos, float sin, float tip, int u) {
        for (int s = -1; s <= 1; s += 2) {
            float wide = 1.15F * s * Math.signum(tip), z = 1.7F;
            float[] a = {0, 0}, b = {wide, 0}, c = {0, tip};
            int color = s < 0 ? u : u + 4;
            float[][] order = s < 0 ? new float[][] {c, b, a, a} : new float[][] {c, a, b, b};
            for (float[] at : order) p.corner(COMPASS_X + at[0] * cos - at[1] * sin, COMPASS_Y + at[0] * sin + at[1] * cos, z, color + 1.5F, 1.5F, 1);
        }
    }

    /** The rest of each hand is behind the board. */
    private static void thumbs(Painter p, LocalPlayer player) {
        Painter skin = new Painter(p.pose, p.to, p.light, 64);
        for (int side = -1; side <= 1; side += 2) {
            float x = side < 0 ? -WIDTH / 2 - 2 : WIDTH / 2 - 5, y = -11, u = side < 0 ? 37 : 45, v = side < 0 ? 62 : 30;
            skin.front(x, y, 7, 3.5F, 2.4F, u, v, 2, 1);
            skin.sides(x, y, 7, 3.5F, -1, 2.4F, u, v, 1, 1, true, true, true, true);
        }
    }
}
