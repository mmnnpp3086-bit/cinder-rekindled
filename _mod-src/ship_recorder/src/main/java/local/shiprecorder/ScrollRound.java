package local.shiprecorder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Which missions the Special Order Scroll has called in this round, for the whole server: everyone gets its turn before
 * one comes again. Kept in ship_missions/scroll_round.txt of the world, one name per line, the latest at the end.
 */
final class ScrollRound {
    /** One of these that was not called yet; if all were, a new round starts with any but the latest. */
    static String next(MinecraftServer server, List<String> missions, RandomSource random) {
        List<String> called = read(server);
        List<String> open = without(missions, called);
        if (open.isEmpty()) {
            open = without(missions, called.subList(called.size() - 1, called.size()));
        }
        List<String> choice = open.isEmpty() ? missions : open;
        return choice.get(random.nextInt(choice.size()));
    }

    /** Remembers that this mission is on its way. */
    static void called(MinecraftServer server, List<String> missions, String name) {
        List<String> called = new ArrayList<>(read(server));
        if (called.containsAll(missions)) {
            called.clear();
        }
        called.remove(name);
        called.add(name);
        try {
            Path file = file(server);
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(temporary, called);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not remember that the scroll called {}", name, e);
        }
    }

    private static List<String> without(List<String> missions, List<String> called) {
        return missions.stream().filter(mission -> !called.contains(mission)).toList();
    }

    private static List<String> read(MinecraftServer server) {
        Path file = file(server);
        try {
            return Files.isRegularFile(file) ? Files.readAllLines(file).stream().filter(line -> !line.isBlank()).toList() : List.of();
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not read which missions the scroll has called", e);
            return List.of();
        }
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("ship_missions").resolve("scroll_round.txt");
    }

    private ScrollRound() {
    }
}
