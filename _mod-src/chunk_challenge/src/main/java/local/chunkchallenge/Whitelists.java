package local.chunkchallenge;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/**
 * Block and mob whitelists, editable in config/chunk_challenge/blocks.txt and mobs.txt
 * (written from the defaults in the jar if missing; re-read on every /start).
 */
public final class Whitelists {
    private static final Logger LOG = LogUtils.getLogger();

    public static List<Block> blocks = List.of(Blocks.STONE);
    public static List<EntityType<?>> mobs = List.of(EntityType.PIG);

    private Whitelists() {}

    public static void reload() {
        List<Block> b = new ArrayList<>();
        for (String id : readLines("blocks.txt")) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
                b.add(BuiltInRegistries.BLOCK.get(rl));
            } else {
                LOG.warn("[chunk_challenge] unknown block in blocks.txt: {}", id);
            }
        }
        List<EntityType<?>> m = new ArrayList<>();
        for (String id : readLines("mobs.txt")) {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl != null && rl.equals(ResourceLocation.withDefaultNamespace("ender_dragon"))) {
                continue; // never spawned as chunk mob (user request)
            }
            if (rl != null && BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) {
                m.add(BuiltInRegistries.ENTITY_TYPE.get(rl));
            } else {
                LOG.warn("[chunk_challenge] unknown mob in mobs.txt: {}", id);
            }
        }
        if (!b.isEmpty()) blocks = List.copyOf(b);
        if (!m.isEmpty()) mobs = List.copyOf(m);
        LOG.info("[chunk_challenge] whitelists loaded: {} blocks, {} mobs", blocks.size(), mobs.size());
    }

    private static List<String> readLines(String name) {
        Path dir = FMLPaths.CONFIGDIR.get().resolve(ChunkChallenge.MOD_ID);
        Path file = dir.resolve(name);
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(dir);
                try (InputStream in = Whitelists.class.getResourceAsStream("/defaults/" + name)) {
                    if (in != null) Files.copy(in, file);
                }
            }
            List<String> out = new ArrayList<>();
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String s = line.strip();
                int hash = s.indexOf('#');
                if (hash >= 0) s = s.substring(0, hash).strip();
                if (!s.isEmpty()) out.add(s);
            }
            return out;
        } catch (IOException e) {
            LOG.error("[chunk_challenge] could not read {}", file, e);
            return List.of();
        }
    }
}
