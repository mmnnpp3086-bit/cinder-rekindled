package local.cinder.client;

import local.cinder.ShopTurn;
import local.cinder.ShopTurnPayload;
import net.lucab.shops.block.entity.AbstractShopEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/**
 * Turning the item of a shop while looking at the shop itself: drag anywhere, scroll, or the buttons at the side.
 * The shop's menu stays open on the server meanwhile, which is also how the server knows which shop is meant.
 */
final class ShopTurnScreen extends Screen {
    private static final int PANEL = 116, ROW = 22;
    private static final float STEP = 15, FINE_STEP = 1, DRAG = 0.8F, SCROLL = 5;

    @Nullable
    private static ShopTurnScreen open;
    /** Orientation of the edited shop's block as last drawn: it is turned along with the ship it stands on. */
    private static final Quaternionf BASE = new Quaternionf();

    private final Screen shopScreen;
    private final ShopTurn.Target target;
    private final boolean free;
    @Nullable
    private Quaternionf turn;
    private boolean unsent;
    private int ticks;

    ShopTurnScreen(Screen shopScreen, ShopTurn.Target target) {
        super(Component.literal("Rotate Display"));
        this.shopScreen = shopScreen;
        this.target = target;
        this.free = !ShopTurn.severalItems(target.shop());
        this.turn = ShopTurn.get(target.shop(), target.top());
    }

    // ---- for the renderer ----

    static boolean edits(AbstractShopEntity shop, boolean top) {
        return open != null && open.target.shop() == shop && open.target.top() == top;
    }

    @Nullable
    static Quaternionf turn() {
        return open.turn;
    }

    static void seen(@Nullable AbstractShopEntity shop, Matrix4f pose) {
        if (open != null && open.target.shop() == shop) pose.getNormalizedRotation(BASE);
    }

    // ---- turning ----

    /** Around an axis given as the player sees it: x to the right, y up, z towards the player. */
    private void rotate(float x, float y, float z, float degrees, boolean snap) {
        float angle = (float) Math.toRadians(degrees);
        Quaternionf now = turn == null ? new Quaternionf() : new Quaternionf(turn);
        if (free) {
            Vector3f axis = new Vector3f(x, y, z);
            Quaternionf frame = new Quaternionf(BASE).mul(ShopTurnClient.facing(target.shop())).conjugate();
            Camera camera = minecraft.gameRenderer.getMainCamera();
            if (y != 0) frame.transform(axis);
            else frame.transform(camera.rotation().transform(axis));
            if (snap) { // the buttons turn around the shop's own axes: take the nearest one
                float ax = Math.abs(axis.x), ay = y != 0 ? 2 : 0, az = Math.abs(axis.z);
                if (ay > ax && ay > az) axis.set(0, Math.signum(axis.y), 0);
                else if (ax > az) axis.set(Math.signum(axis.x), 0, 0);
                else axis.set(0, 0, Math.signum(axis.z));
            }
            now.premul(new Quaternionf().rotationAxis(angle, axis.normalize())).normalize();
        } else {
            if (y == 0) return;
            now.rotationY(ShopTurn.yaw(now) + angle);
        }
        apply(now);
    }

    private void apply(@Nullable Quaternionf value) {
        turn = value;
        ShopTurn.set(target.shop(), target.top(), value); // stays visible until the server's update arrives
        unsent = true;
    }

    private void send() {
        if (!unsent) return;
        unsent = false;
        PacketDistributor.sendToServer(new ShopTurnPayload(turn));
    }

    // ---- screen ----

    @Override
    protected void init() {
        open = this;
        int x = width - PANEL - 8, y = height / 2 - 62;
        pair(x, y, "<", ">", 0, 1, 0, "Turn sideways");
        if (free) {
            pair(x, y += ROW, "\u2191", "\u2193", 1, 0, 0, "Tilt up / down");
            pair(x, y += ROW, "<", ">", 0, 0, -1, "Roll left / right"); // the player looks along -z, so clockwise is around -z
        }
        y += ROW + 4;
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            apply(null);
            send();
        }).bounds(x, y, 56, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> minecraft.setScreen(shopScreen))
                .bounds(x + PANEL - 56, y, 56, 20).build());
    }

    private void pair(int x, int y, String less, String more, int ax, int ay, int az, String tooltip) {
        for (int i = 0; i < 2; i++) {
            int sign = i == 0 ? -1 : 1;
            Button button = Button.builder(Component.literal(i == 0 ? less : more), b -> {
                rotate(ax, ay, az, sign * (hasShiftDown() ? FINE_STEP : STEP), true);
                send();
            }).bounds(i == 0 ? x : x + PANEL - 24, y, 24, 20).tooltip(Tooltip.create(Component.literal(tooltip))).build();
            addRenderableWidget(button);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int x = width - PANEL - 8, top = height / 2 - 82, bottom = height / 2 + (free ? 60 : 16);
        graphics.fill(x - 6, top, width - 2, bottom, 0xB0101010);
        graphics.drawCenteredString(font, title, x + PANEL / 2, top + 7, 0xFFFFFF);
        String[] rows = free ? new String[]{"Turn", "Tilt", "Roll"} : new String[]{"Turn"};
        for (int i = 0; i < rows.length; i++) {
            graphics.drawCenteredString(font, rows[i], x + PANEL / 2, height / 2 - 62 + 6 + i * ROW, 0xE0E0E0);
        }
        int y = height / 2 - 62 + rows.length * ROW + 29;
        graphics.drawCenteredString(font, free ? "Drag / Scroll: free" : "Drag: free", x + PANEL / 2, y, 0xA0A0A0);
        graphics.drawCenteredString(font, "Shift: 1\u00B0 steps", x + PANEL / 2, y + 11, 0xA0A0A0);
        if (!shown()) {
            graphics.drawCenteredString(font, "Set a payment and a product first", width / 2, height / 2 + 20, 0xFF6060);
        }
    }

    private boolean shown() {
        AbstractShopEntity.RendererData data = target.top()
                ? ((net.lucab.shops.block.entity.ShelfShopEntity) target.shop()).rendererDataTop() : target.shop().rendererData();
        return data != null && data.shopFunctional();
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (super.mouseDragged(mouseX, mouseY, button, dx, dy)) return true;
        if (button != 0) return false;
        if (dx != 0) rotate(0, 1, 0, (float) dx * DRAG, false);
        if (dy != 0) rotate(1, 0, 0, (float) dy * DRAG, false);
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        send();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0) rotate(0, 0, -1, (float) scrollY * (hasShiftDown() ? FINE_STEP : SCROLL), false);
        return true;
    }

    @Override
    public void tick() {
        if (++ticks % 5 == 0) send(); // others see it turning, and scrolling has no end of its own
        if (target.shop().isRemoved() || minecraft.player == null) onClose();
    }

    @Override
    public void removed() {
        send();
        if (open == this) open = null;
    }

    /** Escape closes the shop altogether, "Done" goes back to its menu. */
    @Override
    public void onClose() {
        send();
        if (minecraft.player != null) minecraft.player.closeContainer();
        else super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
