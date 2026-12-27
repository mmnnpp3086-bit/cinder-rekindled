package local.cinder;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * What items are worth in emeralds, from assets/cinder/item_prices.json in this jar. Shown in the tooltip on the client
 * and paid by the Slithering Trader on the server.
 */
public final class PriceList {
    private static final String FILE = "/assets/cinder/item_prices.json";

    /** {@code per} pieces are worth {@code count} emeralds. {@code order}: position in the file. */
    public record Price(int count, int per, int order) implements TooltipComponent {}

    private static final Map<String, Price> ITEMS = new HashMap<>();
    private static final Map<String, Price> ITEM_NAMES = new HashMap<>();
    private static final Map<String, Price> PAINTINGS = new HashMap<>();

    static {
        try (var reader = new InputStreamReader(PriceList.class.getResourceAsStream(FILE), StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            read(json, "items", ITEMS, 0);
            read(json, "item_names", ITEM_NAMES, 10_000);
            read(json, "paintings", PAINTINGS, 20_000);
        } catch (Exception e) {
            LogUtils.getLogger().error("Cinder: could not read {}", FILE, e);
        }
    }

    private PriceList() {}

    private static void read(JsonObject json, String key, Map<String, Price> prices, int order) {
        if (!json.has(key)) return;
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject(key).entrySet()) {
            JsonElement value = entry.getValue();
            prices.put(entry.getKey(), value.isJsonObject()
                    ? new Price(value.getAsJsonObject().get("price").getAsInt(), value.getAsJsonObject().get("count").getAsInt(), order++)
                    : new Price(value.getAsInt(), 1, order++));
        }
    }

    @Nullable
    public static Price find(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.is(Items.PAINTING)) {
            CustomData data = stack.getOrDefault(DataComponents.ENTITY_DATA, CustomData.EMPTY);
            return PAINTINGS.get(data.copyTag().getString("variant"));
        }
        Price named = findByName(stack);
        return named != null ? named : ITEMS.get(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }

    /** Special banners are vanilla banners that only differ in their item name. */
    @Nullable
    private static Price findByName(ItemStack stack) {
        Component name = stack.get(DataComponents.ITEM_NAME);
        return name != null && name.getContents() instanceof TranslatableContents contents ? ITEM_NAMES.get(contents.getKey()) : null;
    }

    /** What makes the stack worth its price besides the item itself: the painting's motif or the banner's name and pattern. */
    public static DataComponentPredicate required(ItemStack stack) {
        DataComponentPredicate.Builder builder = DataComponentPredicate.builder();
        if (stack.is(Items.PAINTING)) {
            expect(builder, stack, DataComponents.ENTITY_DATA);
        } else if (findByName(stack) != null) {
            expect(builder, stack, DataComponents.ITEM_NAME);
            expect(builder, stack, DataComponents.BANNER_PATTERNS);
        } else {
            return DataComponentPredicate.EMPTY;
        }
        return builder.build();
    }

    private static <T> void expect(DataComponentPredicate.Builder builder, ItemStack stack, DataComponentType<T> type) {
        T value = stack.get(type);
        if (value != null) builder.expect(type, value);
    }
}
