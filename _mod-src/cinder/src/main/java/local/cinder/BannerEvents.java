package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class BannerEvents {
    private BannerEvents() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(BannerEvents::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(BannerEvents::onDrops);
        NeoForge.EVENT_BUS.addListener(BannerEvents::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(BannerEvents::onPlace);
        NeoForge.EVENT_BUS.addListener(BannerEvents::onBreak);
    }

    /**
     * Another team's banner turns into a black "Enemy Banner" as soon as it is in a player's
     * inventory (picked up, taken from a chest, held on the cursor). Creative players are skipped.
     */
    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isCreative() || player.isSpectator()) return;
        CinderTeam playerTeam = CinderTeam.of(player);
        Inventory inventory = player.getInventory();
        boolean changed = false;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack converted = convert(inventory.getItem(i), playerTeam, player.level().getGameTime());
            if (converted != null) {
                inventory.setItem(i, converted);
                changed = true;
            }
        }
        ItemStack carried = player.containerMenu.getCarried();
        ItemStack convertedCarried = convert(carried, playerTeam, player.level().getGameTime());
        if (convertedCarried != null) {
            player.containerMenu.setCarried(convertedCarried);
            changed = true;
        }
        if (changed) {
            player.containerMenu.broadcastChanges();
        }
    }

    /** Enemy banner / Enemy Candle Holder replacing {@code stack}, or null if the stack stays as it is. */
    private static ItemStack convert(ItemStack stack, CinderTeam playerTeam, long gameTime) {
        if (stack.isEmpty()) return null;
        ItemStack holder = GuardHolders.convert(stack, playerTeam, gameTime);
        if (holder != null) return holder;
        CinderTeam bannerTeam = TeamBanners.teamOf(stack);
        return bannerTeam != null && bannerTeam != playerTeam ? TeamBanners.createEnemy(stack.getCount()) : null;
    }

    /** Broken team/enemy banners drop the full team banner again (with its adventure placement rule). */
    private static void onDrops(BlockDropsEvent event) {
        if (!(event.getState().getBlock() instanceof AbstractBannerBlock)) return;
        for (ItemEntity drop : event.getDrops()) {
            ItemStack stack = drop.getItem();
            ItemStack fixed = TeamBanners.normalize(stack);
            if (fixed != stack) drop.setItem(fixed);
        }
    }

    /**
     * Client + server: holding a team banner, a non-creative player can only use it on a Banner Stone
     * (stops the client from predicting a placement the server would undo).
     */
    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.isCreative() || TeamBanners.teamOf(event.getItemStack()) == null) return;
        if (event.getLevel().getBlockState(event.getPos()).getBlock() instanceof BannerStoneBlock) return;
        event.setUseItem(TriState.FALSE);
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        LevelAccessor level = event.getLevel();
        if (level.isClientSide() || !(event.getPlacedBlock().getBlock() instanceof AbstractBannerBlock banner)) return;
        boolean onStone = BannerStoneBlock.isOnBannerStone(level, event.getPos());

        // team banners can only be placed on Banner Stones (creative players may place them anywhere)
        if (!onStone) {
            if (event.getEntity() instanceof Player player && !player.isCreative()
                    && level.getBlockEntity(event.getPos()) instanceof BannerBlockEntity be
                    && TeamBanners.teamOfName(be.components().get(DataComponents.ITEM_NAME)) != null) {
                event.setCanceled(true);
                player.displayClientMessage(Component.literal("Team Banners can only be placed on a Banner Stone")
                        .withStyle(ChatFormatting.RED), true);
            }
            return;
        }

        CinderTeam team = CinderTeam.byDyeColor(banner.getColor());
        if (team == null || level.getServer() == null) return;
        playFromStone(level, event.getPos(), SoundEvents.BEACON_ACTIVATE);
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        LevelAccessor level = event.getLevel();
        if (level.isClientSide() || !(event.getState().getBlock() instanceof AbstractBannerBlock banner)) return;
        if (!BannerStoneBlock.isOnBannerStone(level, event.getPos())) return;
        CinderTeam team = CinderTeam.byDyeColor(banner.getColor());
        if (team == null || level.getServer() == null) return;
        // the banner is still there: the stone is lost if it was captured with exactly the needed number of banners
        BlockPos stone = BannerStoneBlock.stoneOf(level, event.getPos());
        if (BannerStoneBlock.bannerCounts(level, stone)[team.ordinal()] == BannerStoneBlock.BANNERS_TO_CAPTURE) {
            level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Team ").withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(team.teamName).withStyle(team.color))
                    .append(Component.literal(" lost a Banner Stone!").withStyle(ChatFormatting.GRAY)), false);
        }
        playFromStone(level, event.getPos(), SoundEvents.BEACON_DEACTIVATE);
    }

    /** Blocks in front of the listener at which a directional Banner Stone sound is placed. */
    private static final float DIRECTIONAL_OFFSET = 2.0f;

    /**
     * Map-wide Banner Stone sound. Players in the stone's dimension hear it from the stone's direction
     * (re-aimed every tick on the client while it plays); players in other dimensions, or without the
     * Cinder client, hear it at their own position as before.
     */
    private static void playFromStone(LevelAccessor level, BlockPos bannerPos, SoundEvent sound) {
        MinecraftServer server = level.getServer();
        if (server == null) return;
        var holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        Vec3 origin = Vec3.atCenterOf(bannerPos); // banner sits on/at the stone, close enough for direction
        Level stoneLevel = level instanceof Level l ? l : null;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            long seed = p.getRandom().nextLong();
            if (stoneLevel != null && p.level() == stoneLevel && p.connection.hasChannel(DirectionalSoundPayload.TYPE)) {
                PacketDistributor.sendToPlayer(p, new DirectionalSoundPayload(holder, SoundSource.MASTER,
                        origin.x, origin.y, origin.z, DIRECTIONAL_OFFSET, 1.0f, 1.0f, seed));
            } else {
                p.connection.send(new ClientboundSoundPacket(holder, SoundSource.MASTER,
                        p.getX(), p.getY(), p.getZ(), 1.0f, 1.0f, seed));
            }
        }
    }
}
