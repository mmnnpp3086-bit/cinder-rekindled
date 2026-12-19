package local.cinder;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import java.util.List;

/**
 * Shapeless crafting recipe ("cinder:shapeless_keep") whose "keep" ingredient is handed back unchanged
 * (one item per matching slot) instead of being consumed or replaced by its normal crafting remainder.
 * Example: Medicinal Bandage gives the full Maple Syrup Bottle back.
 */
public class ShapelessKeepRecipe extends ShapelessRecipe {
    private final ItemStack result;
    private final Ingredient keep;

    public ShapelessKeepRecipe(String group, CraftingBookCategory category, ItemStack result,
                               NonNullList<Ingredient> ingredients, Ingredient keep) {
        super(group, category, result, ingredients);
        this.result = result;
        this.keep = keep;
    }

    public Ingredient keep() {
        return keep;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = super.getRemainingItems(input);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (!stack.isEmpty() && keep.test(stack)) {
                remaining.set(i, stack.copyWithCount(1));
            }
        }
        return remaining;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return CinderRegistry.SHAPELESS_KEEP.get();
    }

    public static class Serializer implements RecipeSerializer<ShapelessKeepRecipe> {
        private static final MapCodec<ShapelessKeepRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(ShapelessRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC)
                        .forGetter(ShapelessRecipe::category),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(r -> r.result),
                Ingredient.CODEC_NONEMPTY.listOf().fieldOf("ingredients").flatXmap(Serializer::toList,
                        list -> DataResult.success(List.copyOf(list))).forGetter(ShapelessRecipe::getIngredients),
                Ingredient.CODEC_NONEMPTY.fieldOf("keep").forGetter(ShapelessKeepRecipe::keep)
        ).apply(i, ShapelessKeepRecipe::new));

        private static DataResult<NonNullList<Ingredient>> toList(List<Ingredient> list) {
            Ingredient[] arr = list.stream().filter(ing -> !ing.isEmpty()).toArray(Ingredient[]::new);
            if (arr.length == 0) return DataResult.error(() -> "No ingredients for shapeless recipe");
            if (arr.length > 9) return DataResult.error(() -> "Too many ingredients for shapeless recipe");
            return DataResult.success(NonNullList.of(Ingredient.EMPTY, arr));
        }

        private static final StreamCodec<RegistryFriendlyByteBuf, ShapelessKeepRecipe> STREAM_CODEC =
                StreamCodec.of(Serializer::write, Serializer::read);

        private static ShapelessKeepRecipe read(RegistryFriendlyByteBuf buf) {
            String group = buf.readUtf();
            CraftingBookCategory category = buf.readEnum(CraftingBookCategory.class);
            int n = buf.readVarInt();
            NonNullList<Ingredient> ingredients = NonNullList.withSize(n, Ingredient.EMPTY);
            ingredients.replaceAll(ing -> Ingredient.CONTENTS_STREAM_CODEC.decode(buf));
            ItemStack result = ItemStack.STREAM_CODEC.decode(buf);
            Ingredient keep = Ingredient.CONTENTS_STREAM_CODEC.decode(buf);
            return new ShapelessKeepRecipe(group, category, result, ingredients, keep);
        }

        private static void write(RegistryFriendlyByteBuf buf, ShapelessKeepRecipe r) {
            buf.writeUtf(r.getGroup());
            buf.writeEnum(r.category());
            buf.writeVarInt(r.getIngredients().size());
            for (Ingredient ing : r.getIngredients()) Ingredient.CONTENTS_STREAM_CODEC.encode(buf, ing);
            ItemStack.STREAM_CODEC.encode(buf, r.result);
            Ingredient.CONTENTS_STREAM_CODEC.encode(buf, r.keep);
        }

        @Override
        public MapCodec<ShapelessKeepRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ShapelessKeepRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
