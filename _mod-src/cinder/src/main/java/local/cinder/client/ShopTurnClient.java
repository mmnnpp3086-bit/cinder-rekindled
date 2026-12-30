package local.cinder.client;

import com.mojang.blaze3d.vertex.PoseStack;
import local.cinder.Cinder;
import local.cinder.ShopTurn;
import net.lucab.shops.block.entity.AbstractShopEntity;
import net.lucab.shops.block.entity.RugShopEntity;
import net.lucab.shops.block.entity.ShelfShopEntity;
import net.lucab.shops.screen.ShopScreenOwner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/** Draws the items of Spud's Shops turned the way {@link ShopTurn} says, and adds the button to the owner's shop screen. */
public final class ShopTurnClient {
    private static final int WARNING_TAB = 4;

    /** The shop being drawn right now (render thread only) and the pose its block is drawn in. */
    @Nullable
    private static AbstractShopEntity shop;
    private static boolean top;
    private static PoseStack pose;
    private static final Matrix4f BASE = new Matrix4f();

    private ShopTurnClient() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post event) -> {
            if (!(event.getScreen() instanceof ShopScreenOwner screen)) return;
            Minecraft mc = Minecraft.getInstance();
            ShopTurn.Target target = ShopTurn.target(screen.getMenu(), mc.player);
            if (target != null && target.mayEdit()) event.addListener(new TurnTab(screen, target));
        });
    }

    // ---- drawing ----

    public static void begin(BlockEntity entity, PoseStack stack) {
        shop = entity instanceof AbstractShopEntity s ? s : null;
        top = false;
        pose = stack;
        BASE.set(stack.last().pose());
        ShopTurnScreen.seen(shop, BASE);
    }

    public static void beginShelf(Object data) {
        top = shop instanceof ShelfShopEntity shelf && data == shelf.rendererDataTop();
    }

    /** From the shop's own frame (facing north, unturned block) to its block's frame. */
    static Quaternionf facing(AbstractShopEntity shop) {
        return new Quaternionf().rotationY((float) Math.toRadians(switch (shop.getCachedFacingDirection()) {
            case EAST -> 270;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        }));
    }

    /** Called with the pose the item would be drawn in, its centre being the origin; every caller pops it right after. */
    public static void turnItem() {
        if (shop == null) return;
        Quaternionf turn = ShopTurnScreen.edits(shop, top) ? ShopTurnScreen.turn() : ShopTurn.get(shop, top);
        if (turn == null) return;
        // shop frame -> world; the base pose is more than a translation on moving ships
        Quaternionf frame = BASE.getNormalizedRotation(new Quaternionf()).mul(facing(shop));
        Matrix4f matrix = pose.last().pose();
        Matrix3f normal = pose.last().normal();

        if (ShopTurn.severalItems(shop)) {
            // Each item turns in place: blocks around their upright axis, flat items within their own plane. Some are drawn
            // flipped, so look at where the axis points to keep them all turning the same way.
            AbstractShopEntity.RendererData data = top ? ((ShelfShopEntity) shop).rendererDataTop() : shop.rendererData();
            boolean block = data.stockDisplayType();
            Vector3f axis = matrix.transformDirection(block ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, 1));
            new Quaternionf(frame).conjugate().transform(axis);
            float angle = axis.y - axis.z >= 0 ? ShopTurn.yaw(turn) : -ShopTurn.yaw(turn);
            pose.mulPose(block ? new Quaternionf().rotationY(angle) : new Quaternionf().rotationZ(angle));
            return;
        }

        Vector3f centre = matrix.getTranslation(new Vector3f());
        if (shop instanceof RugShopEntity) { // tumbles by itself until its owner gives it an orientation
            Quaternionf still = BASE.getNormalizedRotation(new Quaternionf());
            float scale = matrix.getScale(new Vector3f()).x;
            matrix.translationRotateScale(centre, still, scale);
            normal.set(still);
        }
        Quaternionf world = new Quaternionf(frame).mul(turn).mul(frame.conjugate());
        matrix.set(new Matrix4f().translationRotate(centre, world).translate(-centre.x, -centre.y, -centre.z).mul(matrix));
        normal.set(new Matrix3f().rotation(world).mul(normal));
    }

    // ---- button ----

    /** Looks like the shop screen's own tabs and sits opposite of them, left of the player's inventory. */
    private static final class TurnTab extends AbstractWidget {
        private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "textures/gui/shop_turn.png");
        private static final ResourceLocation TAB = ResourceLocation.fromNamespaceAndPath("spudaciousshops", "textures/gui/tab_deselected.png");
        private static final ResourceLocation TAB_HOVER = ResourceLocation.fromNamespaceAndPath("spudaciousshops", "textures/gui/tab_hover.png");
        private final ShopScreenOwner screen;
        private final ShopTurn.Target target;

        TurnTab(ShopScreenOwner screen, ShopTurn.Target target) {
            super(screen.getGuiLeft() + 3, screen.getGuiTop() + 174, 22, 22, Component.literal("Rotate Display"));
            this.screen = screen;
            this.target = target;
            setTooltip(Tooltip.create(getMessage()));
        }

        private boolean hidden() { // the shop's "delete yourself" warning covers everything
            return screen.getMenu().getActiveTab() == WARNING_TAB;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (hidden()) return;
            int x = getX() - 3, y = getY() - 6;
            graphics.blit(isHoveredOrFocused() ? TAB_HOVER : TAB, x, y, 32, 32, 0, 0, 32, 32, 32, 32);
            graphics.blit(ICON, x + 6, y + 9, 16, 16, 0, 0, 16, 16, 16, 16);
        }

        @Override
        protected boolean isValidClickButton(int button) {
            return !hidden() && super.isValidClickButton(button);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            Minecraft.getInstance().setScreen(new ShopTurnScreen(screen, target));
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
