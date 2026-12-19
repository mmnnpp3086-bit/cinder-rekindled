package local.recipelock;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

@Mod(RecipeLock.MOD_ID)
public class RecipeLock {
    public static final String MOD_ID = "recipe_lock";
    public static final Logger LOG = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static Path dir() {
        return FMLPaths.CONFIGDIR.get().resolve(MOD_ID);
    }

    public RecipeLock() {
        ensureDefaults();
    }

    /** Settings, re-read on every recipe reload (world load and /reload). */
    public record Settings(Set<String> disabledTypes, Set<ResourceLocation> keep, Set<String> keepNamespaces) {
        public boolean isKept(ResourceLocation id) {
            return keep.contains(id) || keepNamespaces.contains(id.getNamespace());
        }
    }

    public static Settings loadSettings() {
        ensureDefaults();
        Set<String> types = new HashSet<>();
        Set<ResourceLocation> keep = new HashSet<>();
        Set<String> keepNs = new HashSet<>();
        try (Reader r = Files.newBufferedReader(dir().resolve("config.json"), StandardCharsets.UTF_8)) {
            JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
            for (JsonElement e : arr(o, "disabled_types")) types.add(e.getAsString());
            for (JsonElement e : arr(o, "keep_recipes")) {
                ResourceLocation id = ResourceLocation.tryParse(e.getAsString());
                if (id != null) keep.add(id);
            }
            for (JsonElement e : arr(o, "keep_namespaces")) keepNs.add(e.getAsString());
        } catch (Exception ex) {
            LOG.error("[recipe_lock] Could not read config.json, disabling nothing", ex);
        }
        return new Settings(types, keep, keepNs);
    }

    private static JsonArray arr(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    /**
     * Loads config/recipe_lock/recipes/&lt;namespace&gt;/&lt;path&gt;.json as recipe "namespace:path".
     * Using an existing id (e.g. recipes/minecraft/stick.json) replaces that recipe.
     */
    public static Map<ResourceLocation, JsonElement> loadCustomRecipes() {
        Map<ResourceLocation, JsonElement> out = new HashMap<>();
        Path root = dir().resolve("recipes");
        if (!Files.isDirectory(root)) return out;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                Path rel = root.relativize(file);
                if (rel.getNameCount() < 2) {
                    LOG.warn("[recipe_lock] {} must be inside a namespace folder (e.g. recipes/minecraft/...)", rel);
                    continue;
                }
                String ns = rel.getName(0).toString();
                String path = rel.subpath(1, rel.getNameCount()).toString().replace('\\', '/');
                path = path.substring(0, path.length() - ".json".length());
                ResourceLocation id = ResourceLocation.tryBuild(ns, path);
                if (id == null) {
                    LOG.warn("[recipe_lock] Invalid recipe id from file {} (use lowercase a-z, 0-9, _ only)", rel);
                    continue;
                }
                try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    out.put(id, JsonParser.parseReader(r));
                } catch (Exception ex) {
                    LOG.error("[recipe_lock] Broken JSON in {}", rel, ex);
                }
            }
        } catch (IOException ex) {
            LOG.error("[recipe_lock] Could not read recipes folder", ex);
        }
        return out;
    }

    private static void ensureDefaults() {
        try {
            Files.createDirectories(dir().resolve("recipes"));
            Path cfg = dir().resolve("config.json");
            if (!Files.exists(cfg)) {
                JsonObject o = new JsonObject();
                o.addProperty("_info", "disabled_types: recipe types to remove completely (e.g. minecraft:crafting, minecraft:smelting, create:mixing). "
                        + "keep_recipes: recipe ids that stay anyway. keep_namespaces: mods whose recipes stay. "
                        + "Own recipes: config/recipe_lock/recipes/<namespace>/<name>.json - they are always kept. Apply with /reload.");
                JsonArray types = new JsonArray();
                types.add("minecraft:crafting");
                o.add("disabled_types", types);
                o.add("keep_recipes", new JsonArray());
                o.add("keep_namespaces", new JsonArray());
                Files.writeString(cfg, GSON.toJson(o), StandardCharsets.UTF_8);
            }
        } catch (IOException ex) {
            LOG.error("[recipe_lock] Could not create default config", ex);
        }
    }

    public static List<String> describe(Settings s) {
        return List.of("types=" + s.disabledTypes(), "keep=" + s.keep().size(), "keepNamespaces=" + s.keepNamespaces());
    }
}
