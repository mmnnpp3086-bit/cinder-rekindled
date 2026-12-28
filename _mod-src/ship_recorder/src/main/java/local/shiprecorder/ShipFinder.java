package local.shiprecorder;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.HoldingSubLevel;
import dev.ryanhcode.sable.sublevel.storage.holding.GlobalSavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunk;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelStorage;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.world.level.ChunkPos;

/** Gets a ship by its id, wherever it is parked: Sable itself only loads ships whose chunks are loaded. */
final class ShipFinder {
    private static final Pattern REGION = Pattern.compile("r\\.(-?\\d+)\\.(-?\\d+)\\.slvlr");
    private static final int REGION_CHUNKS = 32;

    @Nullable
    static ServerSubLevel getOrLoad(ServerSubLevelContainer container, UUID id) {
        if (container.getSubLevel(id) instanceof ServerSubLevel loaded) {
            return loaded.isRemoved() ? null : loaded;
        }
        SubLevelHoldingChunkMap ships = container.getHoldingChunkMap();
        Map<Long, SubLevelHoldingChunk> inMemory = chunksInMemory(ships);
        ChunkPos at = null;
        for (SubLevelHoldingChunk chunk : List.copyOf(inMemory.values())) {
            for (HoldingSubLevel ship : chunk.getLoadedHoldingSubLevels()) {
                if (ship.data().uuid().equals(id)) {
                    at = chunk.getChunkPos();
                }
            }
        }
        if (at == null) {
            at = findOnDisk(ships.getStorage(), inMemory, id);
        }
        if (at == null) {
            return null;
        }
        // of the pointer only the chunk is used
        ships.snatchAndLoad(new GlobalSavedSubLevelPointer(at, (short) 0, (short) 0), id);
        return container.getSubLevel(id) instanceof ServerSubLevel loaded ? loaded : null;
    }

    @SuppressWarnings("unchecked")
    private static Map<Long, SubLevelHoldingChunk> chunksInMemory(SubLevelHoldingChunkMap ships) {
        try {
            Field field = SubLevelHoldingChunkMap.class.getDeclaredField("loadedHoldingChunks");
            field.setAccessible(true);
            return (Map<Long, SubLevelHoldingChunk>) field.get(ships);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("This version of Sable stores its ships differently", e);
        }
    }

    @Nullable
    private static ChunkPos findOnDisk(SubLevelStorage storage, Map<Long, SubLevelHoldingChunk> inMemory, UUID id) {
        List<Path> files;
        try (Stream<Path> all = Files.list(storage.getFolder())) {
            files = all.toList();
        } catch (IOException e) {
            ShipRecorder.LOGGER.error("Could not list the saved ships", e);
            return null;
        }
        for (Path file : files) {
            Matcher name = REGION.matcher(file.getFileName().toString());
            if (!name.matches()) {
                continue;
            }
            int startX = Integer.parseInt(name.group(1)) * REGION_CHUNKS;
            int startZ = Integer.parseInt(name.group(2)) * REGION_CHUNKS;
            for (int i = 0; i < REGION_CHUNKS * REGION_CHUNKS; i++) {
                ChunkPos pos = new ChunkPos(startX + i % REGION_CHUNKS, startZ + i / REGION_CHUNKS);
                SubLevelHoldingChunk chunk = inMemory.containsKey(pos.toLong()) ? null : storage.attemptLoadHoldingChunk(pos);
                if (chunk == null) {
                    continue;
                }
                for (SavedSubLevelPointer pointer : chunk.getSubLevelPointers()) {
                    SubLevelData ship = storage.attemptLoadSubLevel(pos, pointer);
                    if (ship != null && ship.uuid().equals(id)) {
                        return pos;
                    }
                }
            }
        }
        return null;
    }

    private ShipFinder() {
    }
}
