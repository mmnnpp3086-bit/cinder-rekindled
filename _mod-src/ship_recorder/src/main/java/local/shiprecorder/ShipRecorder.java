package local.shiprecorder;

import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePostPhysicsTickEvent;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Unit;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.slf4j.Logger;

@Mod(ShipRecorder.ID)
public final class ShipRecorder {
    public static final String ID = "ship_recorder";
    static final Logger LOGGER = LogUtils.getLogger();
    /** Keeps the ship and the chunks around it loaded while it flies without players nearby. */
    private static final SubLevelLoadingTicketType<Unit> TICKET =
        SubLevelLoadingTicketType.create(ResourceLocation.fromNamespaceAndPath(ID, "playback"), Unit.CODEC);

    static final Map<UUID, Recording> RECORDINGS = new LinkedHashMap<>();
    static final Map<UUID, Playback> PLAYBACKS = new LinkedHashMap<>();

    public ShipRecorder() {
        NeoForge.EVENT_BUS.addListener(ShipRecorderCommand::register);
        NeoForge.EVENT_BUS.addListener(ShipRecorder::onPrePhysics);
        NeoForge.EVENT_BUS.addListener(ShipRecorder::onPostPhysics);
        NeoForge.EVENT_BUS.addListener(ShipRecorder::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ShipRecorder::onServerStopping);
    }

    static void startPlayback(Playback playback) {
        ServerSubLevel ship = playback.ship;
        ServerSubLevelContainer container = SubLevelContainer.getContainer(ship.getLevel());
        container.addForceLoadTicket(ship, TICKET, Unit.INSTANCE);
        PLAYBACKS.put(ship.getUniqueId(), playback);
        playback.begin(container.physicsSystem());
    }

    /** Hands the ship back to normal physics. */
    static boolean release(ServerSubLevel ship) {
        if (PLAYBACKS.remove(ship.getUniqueId()) == null) {
            return false;
        }
        removeTicket(ship);
        return true;
    }

    private static void removeTicket(ServerSubLevel ship) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(ship.getLevel());
        if (container != null) {
            container.removeForceLoadTicket(ship, TICKET, Unit.INSTANCE);
        }
    }

    /** Ends a recording and saves it. */
    static Route finish(MinecraftServer server, Recording recording) throws IOException {
        RECORDINGS.remove(recording.ship.getUniqueId());
        Route route = recording.toRoute();
        route.save(server, recording.name);
        return route;
    }

    private static void onPrePhysics(ForgeSablePrePhysicsTickEvent event) {
        for (Playback playback : PLAYBACKS.values()) {
            if (isDriven(playback, event.getPhysicsSystem().getLevel())) {
                playback.beforeSubstep(event.getPhysicsSystem(), event.getTimeStep());
            }
        }
    }

    private static void onPostPhysics(ForgeSablePostPhysicsTickEvent event) {
        for (Playback playback : PLAYBACKS.values()) {
            if (isDriven(playback, event.getPhysicsSystem().getLevel())) {
                playback.afterSubstep(event.getPhysicsSystem());
            }
        }
    }

    private static boolean isDriven(Playback playback, Object level) {
        return playback.ship.getLevel() == level && !playback.ship.isRemoved();
    }

    private static void onLevelTick(LevelTickEvent.Post event) {
        MinecraftServer server = event.getLevel().getServer();
        if (server == null) {
            return;
        }
        for (Recording recording : RECORDINGS.values().toArray(Recording[]::new)) {
            if (recording.ship.getLevel() != event.getLevel()) {
                continue;
            }
            boolean gone = recording.ship.isRemoved();
            if (!gone) {
                recording.sample();
            }
            if (gone || recording.size() >= Recording.MAX_TICKS) {
                saveQuietly(server, recording);
            }
        }
        for (Iterator<Playback> it = PLAYBACKS.values().iterator(); it.hasNext();) {
            Playback playback = it.next();
            if (playback.ship.getLevel() == event.getLevel() && playback.ship.isRemoved()) {
                LOGGER.info("Ship {} is gone, playback of route {} ended", playback.ship, playback.name);
                it.remove();
            }
        }
    }

    private static void saveQuietly(MinecraftServer server, Recording recording) {
        try {
            Route route = finish(server, recording);
            LOGGER.info("Recording {} ended by itself after {} ticks and was saved", recording.name, route.size());
        } catch (IOException e) {
            LOGGER.error("Could not save ship route {}", recording.name, e);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        for (Recording recording : RECORDINGS.values().toArray(Recording[]::new)) {
            saveQuietly(event.getServer(), recording);
        }
        for (Playback playback : PLAYBACKS.values()) {
            removeTicket(playback.ship);
        }
        PLAYBACKS.clear();
    }
}
