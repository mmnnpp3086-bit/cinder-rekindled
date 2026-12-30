package local.shiprecorder;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Starts missions and brings their ships home. The ship itself flies and is never deleted: at the end, when it is
 * stopped, when the server stops and after a crash it goes back to where it was parked. A mission can be switched to
 * fly a copy instead, which is removed at the end.
 * Other mods may call {@link #start(ServerPlayer, String)}.
 */
public final class MobDrops {
    private static final String ON_ITS_WAY = "A drop is already on its way!";
    /** Name of flying copies, by which leftovers of a stopped server are found. */
    private static final String COPY = "shiprec_mission_";
    /** World saves after which a ship that is back is surely stored at its place. */
    private static final int SAVES = 2;
    /** Missions whose ship is back, with the world saves until the file with its place can go. */
    private static final Map<String, Integer> BACK = new HashMap<>();
    /** Missions whose ship could not be brought home, to report it only once. */
    private static final Set<String> LOST = new HashSet<>();

    /**
     * For the Special Order Scroll in Cinder.jar: starts one of the missions that it may call without any message, at
     * random but each once before one comes again. Only on the server thread. New missions take part by themselves.
     *
     * @param name only flown if no mission may be called; the scroll asks for "sybau", the first one there was
     * @return null if the ship is on its way, else a short reason for the player
     */
    @Nullable
    public static String start(ServerPlayer caller, String name) {
        MinecraftServer server = caller.server;
        if (ShipRecorder.PLAYBACKS.values().stream().anyMatch(p -> p.run != null && !p.ship.isRemoved())) {
            return ON_ITS_WAY;
        }
        List<String> choice = Mission.list(server).stream().filter(mission -> isForScroll(server, mission)).toList();
        if (choice.isEmpty()) {
            return start(server, name);
        }
        String next = ScrollRound.next(server, choice, server.overworld().getRandom());
        String problem = start(server, next);
        if (problem == null) {
            ScrollRound.called(server, choice, next);
        }
        return problem;
    }

    private static boolean isForScroll(MinecraftServer server, String name) {
        try {
            Mission mission = Mission.load(server, name);
            return mission != null && mission.scroll();
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("The scroll leaves out mission {}", name, e);
            return false;
        }
    }

    @Nullable
    static String start(MinecraftServer server, String name) {
        if (find(name) != null) {
            return ON_ITS_WAY;
        }
        Playback playback = null;
        ServerSubLevel copied = null;
        try {
            Mission mission = Mission.load(server, name);
            ServerLevel level = mission == null ? null : level(server, mission);
            if (level == null) {
                return "There is no such drop!";
            }
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            Mission.Flight flight = mission.fly();
            if (ShipCopy.isWanted(server, name)) {
                if (container.getSubLevel(mission.ship()) instanceof ServerSubLevel original) {
                    ShipCopy.save(server, name, original);
                } else if (!ShipCopy.exists(server, name)) {
                    return "The ship could not be found!";
                }
                Vector3d position = new Vector3d();
                Quaterniond orientation = new Quaterniond();
                flight.route().sample(0.0, position, orientation);
                ShipCopy.Copy copy = ShipCopy.build(container, name, position, orientation);
                copied = copy.ship();
                copied.setName(COPY + name);
                playback = new Playback(copied, name, flight.route(), mission.shake(), new MissionRun(mission, copied, flight.arrivals(), copy.offset(), null));
                ShipRecorder.startPlayback(playback);
                return null;
            }
            ServerSubLevel ship = ShipFinder.getOrLoad(container, mission.ship());
            if (ship == null) {
                return "The ship could not be found!";
            }
            // after a crash it may still stand where another mission left it
            if (!ShipRecorder.PLAYBACKS.containsKey(ship.getUniqueId())) {
                tidy(level);
            }
            if (ShipRecorder.PLAYBACKS.containsKey(ship.getUniqueId())) {
                return "The ship is busy!";
            }
            Home home = BACK.containsKey(name) ? null : Home.read(server, name);
            if (home == null) {
                home = Home.of(ship);
                home.write(server, name);
            }
            BACK.remove(name);
            forgetOtherHomes(server, mission);
            playback = new Playback(ship, name, flight.route(), mission.shake(), new MissionRun(mission, ship, flight.arrivals(), Vec3i.ZERO, home));
            ShipRecorder.startPlayback(playback);
            return null;
        } catch (IOException | RuntimeException e) {
            ShipRecorder.LOGGER.error("Could not start mission {}", name, e);
            if (playback != null) {
                end(playback);
            } else if (copied != null) {
                remove(copied);
            }
            return "The drop could not be started!";
        }
    }

    /** Several missions may fly the same ship. Only the place from before this flight counts. */
    private static void forgetOtherHomes(MinecraftServer server, Mission mission) {
        for (String other : Mission.list(server)) {
            if (other.equals(mission.name())) {
                continue;
            }
            try {
                Mission found = Mission.load(server, other);
                if (found != null && found.ship().equals(mission.ship())) {
                    BACK.remove(other);
                    Home.delete(server, other);
                }
            } catch (IOException e) {
                ShipRecorder.LOGGER.error("Could not read mission {}", other, e);
            }
        }
    }

    /** Ends a mission at once and brings its ship home. */
    static boolean stop(String name) {
        Playback playback = find(name);
        if (playback == null) {
            return false;
        }
        end(playback);
        return true;
    }

    /** The ship goes home. If it does not exist any more, there is nothing left to do. */
    static void end(Playback playback) {
        MinecraftServer server = playback.ship.getLevel().getServer();
        try {
            playback.run.end();
        } catch (RuntimeException e) {
            ShipRecorder.LOGGER.error("Could not clear mission {}", playback.name, e);
        }
        Home home = playback.run.home;
        if (home == null) {
            remove(playback.ship);
            return;
        }
        if (playback.ship.isRemoved()) {
            ShipRecorder.release(playback.ship);
            Home.delete(server, playback.name);
            return;
        }
        bringHome(playback.ship, playback.name, home);
    }

    private static void remove(ServerSubLevel copy) {
        ShipRecorder.release(copy);
        if (!copy.isRemoved()) {
            SubLevelContainer.getContainer(copy.getLevel()).removeSubLevel(copy, SubLevelRemovalReason.REMOVED);
        }
    }

    /** Remembers the blocks of the ship for copies. */
    static boolean saveShip(MinecraftServer server, Mission mission) throws IOException {
        ServerLevel level = level(server, mission);
        if (level == null || !(SubLevelContainer.getContainer(level).getSubLevel(mission.ship()) instanceof ServerSubLevel original)) {
            return false;
        }
        ShipCopy.save(server, mission.name(), original);
        return true;
    }

    private static void bringHome(ServerSubLevel ship, String name, Home home) {
        Playback.jump(SubLevelContainer.getContainer(ship.getLevel()).physicsSystem(), ship, home.positionFor(ship), home.orientation());
        ShipRecorder.release(ship);
        ShipRecorder.removeTicket(ship);
        BACK.put(name, SAVES);
    }

    @Nullable
    static Playback find(String name) {
        return ShipRecorder.PLAYBACKS.values().stream().filter(p -> p.run != null && p.name.equals(name) && !p.ship.isRemoved()).findFirst().orElse(null);
    }

    /** Now and then: brings ships home whose flight was cut off by a crash. */
    static void tidy(ServerLevel level) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) {
            return;
        }
        for (SubLevel ship : List.copyOf(container.getAllSubLevels())) {
            if (ship.getName() != null && ship.getName().startsWith(COPY) && !ShipRecorder.PLAYBACKS.containsKey(ship.getUniqueId())) {
                ShipRecorder.LOGGER.info("Removing left over mission ship {}", ship.getUniqueId());
                container.removeSubLevel(ship, SubLevelRemovalReason.REMOVED);
            }
        }
        MinecraftServer server = level.getServer();
        for (String name : Mission.list(server)) {
            if (BACK.containsKey(name) || LOST.contains(name) || find(name) != null) {
                continue;
            }
            try {
                Home home = Home.read(server, name);
                Mission mission = home == null ? null : Mission.load(server, name);
                if (mission == null || level(server, mission) != level) {
                    continue;
                }
                ServerSubLevel ship = ShipFinder.getOrLoad(container, mission.ship());
                if (ship == null) {
                    LOST.add(name);
                    ShipRecorder.LOGGER.warn("The ship {} of mission {} is gone, it cannot be brought back", mission.ship(), name);
                    continue;
                }
                bringHome(ship, name, home);
                ShipRecorder.LOGGER.info("Brought the ship of mission {} back to where it was parked", name);
            } catch (IOException | RuntimeException e) {
                LOST.add(name);
                ShipRecorder.LOGGER.error("Could not bring the ship of mission {} back", name, e);
            }
        }
    }

    static void onSave(MinecraftServer server) {
        BACK.entrySet().removeIf(entry -> {
            entry.setValue(entry.getValue() - 1);
            if (entry.getValue() > 0) {
                return false;
            }
            Home.delete(server, entry.getKey());
            return true;
        });
    }

    /** Everything is saved, also the ships at their places. */
    static void onStopped(MinecraftServer server) {
        BACK.keySet().forEach(name -> Home.delete(server, name));
        BACK.clear();
        LOST.clear();
    }

    @Nullable
    private static ServerLevel level(MinecraftServer server, Mission mission) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(mission.dimension())));
    }

    private MobDrops() {
    }
}
