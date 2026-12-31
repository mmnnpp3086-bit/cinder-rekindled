package local.cinder;

import local.cinder.client.CinderClient;
import net.blay09.mods.balm.api.Balm;
import net.blay09.mods.waystones.api.event.BuildWaystoneSelectionMenuEvent;
import net.blay09.mods.waystones.api.event.WaystoneTeleportEvent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@Mod(Cinder.MOD_ID)
public class Cinder {
    public static final String MOD_ID = "cinder";

    public Cinder(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, BannerIncome.SPEC);
        CinderRegistry.register(modBus);
        ArmorItems.register(modBus);
        modBus.addListener(Cinder::registerPayloads);
        modBus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e) ->
                e.put(CinderRegistry.GUN_TRADER.get(), GunTraderEntity.createAttributes().build()));
        modBus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e) ->
                e.put(CinderRegistry.OWL_PRINCESS.get(), OwlPrincessEntity.createAttributes().build()));
        modBus.addListener((net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent e) -> {
            CinderRegistry.ARMORED_VILLAGERS.values().forEach(type ->
                    e.put(type.get(), ArmoredVillagerEntity.createAttributes().build()));
            e.put(CinderRegistry.ARMORED_VILLAGER_GRAY.get(), ArmoredVillagerEntity.createAttributes().build());
            e.put(CinderRegistry.TALLBOY.get(), TallboyEntity.createAttributes().build());
            e.put(CinderRegistry.TALLBOY_CARRIER.get(), TallboyEntity.createAttributes().build());
            e.put(CinderRegistry.SPECILLAGER.get(), SpecillagerEntity.createAttributes().build());
            e.put(CinderRegistry.COMMANDANT.get(), CommandantEntity.createAttributes().build());
            e.put(CinderRegistry.MUSKETEER.get(), MusketeerEntity.createAttributes().build());
            e.put(CinderRegistry.SLITHERING_TRADER.get(), SlitheringTraderEntity.createAttributes().build());
        });

        NeoForge.EVENT_BUS.addListener(Cinder::onServerStarted);
        NeoForge.EVENT_BUS.addListener(Cinder::onServerTick);
        NeoForge.EVENT_BUS.addListener(Cinder::onLogin);
        NeoForge.EVENT_BUS.addListener(Cinder::onLogout);
        NeoForge.EVENT_BUS.addListener(Cinder::onRespawn);
        NeoForge.EVENT_BUS.addListener(GameManager::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(ZoneCommand::register);
        BannerEvents.register();
        GuardHolders.register();
        GuardAlarm.register();
        BellAlarm.register();
        EnderEyeCompass.register();
        NoBlockDrops.register();
        NoStorageBlockPlacing.register();
        LootTableOnlyDrops.register();
        Insurance.register();
        Ai2Effect.register();
        KeytoolItem.register();
        if (net.neoforged.fml.ModList.get().isLoaded(ShopQuickBuy.SHOPS_MOD_ID)) {
            ShopQuickBuy.register();
        }

        Balm.getEvents().onEvent(WaystoneTeleportEvent.Pre.class, GameManager::onTeleportPre);
        Balm.getEvents().onEvent(WaystoneTeleportEvent.Post.class, GameManager::onTeleportPost);
        Balm.getEvents().onEvent(BuildWaystoneSelectionMenuEvent.class, GameManager::onBuildSelectionMenu);
        TeleportationCurse.register();
        GameManager.registerWarpConditions();
        BlackMarket.register();
        if (net.neoforged.fml.ModList.get().isLoaded("inventory_weight")) ContainerWeight.register(modBus);
        RagToBandage.register();
        SprintMomentum.register();
        EcologicalSuccession.register();
        StealGuard.register();
        ArmoredVillagerEntity.register();
        TallboyEntity.register();
        SpecillagerEntity.register();
        CommandantEntity.register();
        MusketeerEntity.register();
        TrialReset.register();
        TrialSpawnerWaypoints.register();
        SlitheringTraderWaypoints.register();
        Teammates.register();
        Stances.register();
        OrnithopterSounds.register();
        boolean powerGrid = net.neoforged.fml.ModList.get().isLoaded(WireSlide.POWERGRID);
        if (powerGrid) {
            WireSlide.register();
            WireCleanup.register();
        }

        if (FMLEnvironment.dist == Dist.CLIENT) {
            CinderClient.init(modBus);
            ZoneTitleOverlay.init(modBus);
            StealClient.init();
            OrnithopterSoundClient.init();
            CommandantClient.init(modBus);
            MusketeerClient.init(modBus);
            OwlPrincessClient.init(modBus);
            Ai2Client.init(modBus);
            KeytoolClient.init(modBus);
            StanceClient.init();
            local.cinder.client.SuccessionOverlay.init(modBus);
            local.cinder.client.GasMaskClient.init(modBus);
            if (CinderRegistry.MEDKIT != null) local.cinder.client.MedkitClient.init(modBus);
            local.cinder.client.WalletClient.init(modBus);
            local.cinder.client.WeaponCrateClient.init(modBus);
            local.cinder.client.ItemCrateClient.init(modBus);
            if (net.neoforged.fml.ModList.get().isLoaded(ShopQuickBuy.SHOPS_MOD_ID)) local.cinder.client.ShopTurnClient.init();
            if (powerGrid) {
                local.cinder.client.WireSlideClient.init();
                local.cinder.client.WireGhostClient.init();
                local.cinder.client.WireDebugCommand.init();
            }
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToClient(ScoresPayload.TYPE, ScoresPayload.CODEC, ScoresPayload::handle)
                .playToClient(ZoneTitlePayload.TYPE, ZoneTitlePayload.CODEC, ZoneTitlePayload::handle)
                .playToClient(CameraLockPayload.TYPE, CameraLockPayload.CODEC, CameraLockPayload::handle)
                .playToClient(StealLockPayload.TYPE, StealLockPayload.CODEC, StealLockPayload::handle)
                .playToClient(SuccessionPayload.TYPE, SuccessionPayload.CODEC, SuccessionPayload::handle)
                .playToClient(WaystoneCooldownPayload.TYPE, WaystoneCooldownPayload.CODEC, WaystoneCooldownPayload::handle)
                .playToClient(DirectionalSoundPayload.TYPE, DirectionalSoundPayload.CODEC, DirectionalSoundPayload::handle)
                .playToClient(BellGlowPayload.TYPE, BellGlowPayload.CODEC, BellGlowPayload::handle)
                .playToClient(WireGonePayload.TYPE, WireGonePayload.CODEC, WireGonePayload::handle)
                .playToClient(BannerStonesPayload.TYPE, BannerStonesPayload.CODEC, BannerStonesPayload::handle)
                .playToClient(GuardHolders.Payload.TYPE, GuardHolders.Payload.CODEC, GuardHolders.Payload::handle)
                .playToClient(GuardBellPayload.TYPE, GuardBellPayload.CODEC, GuardBellPayload::handle)
                .playToClient(TrialSpawnerWaypoints.Payload.TYPE, TrialSpawnerWaypoints.Payload.CODEC, TrialSpawnerWaypoints.Payload::handle)
                .playToClient(SlitheringTraderWaypoints.Payload.TYPE, SlitheringTraderWaypoints.Payload.CODEC, SlitheringTraderWaypoints.Payload::handle)
                .playToClient(Teammates.Payload.TYPE, Teammates.Payload.CODEC, Teammates.Payload::handle)
                .playToClient(OrnithopterSounds.Payload.TYPE, OrnithopterSounds.Payload.CODEC, OrnithopterSounds.Payload::handle)
                .playToClient(Stances.Others.TYPE, Stances.Others.CODEC, Stances.Others::handle)
                .playToServer(Stances.Mine.TYPE, Stances.Mine.CODEC, Stances.Mine::handle)
                .playToServer(ShopTurnPayload.TYPE, ShopTurnPayload.CODEC, ShopTurnPayload::handle)
                .playToServer(WireSlidePayload.TYPE, WireSlidePayload.CODEC, WireSlidePayload::handle);
    }

    private static void onServerStarted(ServerStartedEvent event) {
        GameManager.setupTeams(event.getServer());
    }

    /** Re-sync once per second so /scoreboard edits of cinder_points show up on the HUD too. */
    private static void onServerTick(ServerTickEvent.Post event) {
        int tick = event.getServer().getTickCount();
        if (tick % 20 == 0) {
            GameManager.syncScores(event.getServer());
        }
        if (tick % 5 == 0) {
            GameManager.updateBanners(event.getServer());
            BannerStonesPayload.syncIfChanged(event.getServer());
            BannerIncome.update(event.getServer());
            GameManager.updateZones(event.getServer());
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, GameManager.snapshot(player.server));
            WaystoneCooldowns.sync(player);
            BannerStonesPayload.sendTo(player);
        }
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        GameManager.forgetPlayer(event.getEntity().getUUID());
    }

    /** Show the zone title again after respawning (e.g. back in Wild Territory at spawn). */
    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        GameManager.forgetPlayer(event.getEntity().getUUID());
    }
}
