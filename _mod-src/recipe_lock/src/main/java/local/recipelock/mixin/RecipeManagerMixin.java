package local.recipelock.mixin;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.google.gson.JsonElement;
import local.recipelock.RecipeLock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin {
    @Shadow private Multimap<RecipeType<?>, RecipeHolder<?>> byType;
    @Shadow private Map<ResourceLocation, RecipeHolder<?>> byName;

    @Unique private Set<ResourceLocation> recipeLock$custom = Set.of();

    /** Add/override recipes from config/recipe_lock/recipes before parsing. */
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"))
    private void recipeLock$addCustom(Map<ResourceLocation, JsonElement> recipes, ResourceManager rm, ProfilerFiller p, CallbackInfo ci) {
        Map<ResourceLocation, JsonElement> custom = RecipeLock.loadCustomRecipes();
        recipes.putAll(custom);
        recipeLock$custom = new HashSet<>(custom.keySet());
        if (!custom.isEmpty()) RecipeLock.LOG.info("[recipe_lock] Loaded {} custom recipes", custom.size());
    }

    /** Remove every recipe of a disabled type unless it is custom or whitelisted. */
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("TAIL"))
    private void recipeLock$filter(Map<ResourceLocation, JsonElement> recipes, ResourceManager rm, ProfilerFiller p, CallbackInfo ci) {
        RecipeLock.Settings s = RecipeLock.loadSettings();
        if (s.disabledTypes().isEmpty()) return;

        ImmutableMap.Builder<ResourceLocation, RecipeHolder<?>> names = ImmutableMap.builder();
        ImmutableMultimap.Builder<RecipeType<?>, RecipeHolder<?>> types = ImmutableMultimap.builder();
        int removed = 0;
        for (RecipeHolder<?> holder : byName.values()) {
            ResourceLocation typeId = BuiltInRegistries.RECIPE_TYPE.getKey(holder.value().getType());
            boolean disabled = typeId != null && s.disabledTypes().contains(typeId.toString());
            if (disabled && !recipeLock$custom.contains(holder.id()) && !s.isKept(holder.id())) {
                removed++;
                continue;
            }
            names.put(holder.id(), holder);
            types.put(holder.value().getType(), holder);
        }
        byName = names.build();
        byType = types.build();
        RecipeLock.LOG.info("[recipe_lock] Removed {} recipes ({})", removed, String.join(", ", RecipeLock.describe(s)));
    }
}
