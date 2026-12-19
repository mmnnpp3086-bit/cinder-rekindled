package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Team banners are vanilla banners in the team colour with a fixed item name and an adventure-mode
 * "can be placed on: Banner Stone" component. The item name survives placing/breaking (vanilla banner
 * loot copies it), so dropped banners can be turned back into full team banners.
 */
public final class TeamBanners {
    private static final String KEY_PREFIX = "item.cinder.";
    public static final String ENEMY_KEY = KEY_PREFIX + "enemy_team_banner";

    private TeamBanners() {}

    public static String key(CinderTeam team) {
        return KEY_PREFIX + team.name().toLowerCase(java.util.Locale.ROOT) + "_team_banner";
    }

    public static ItemStack create(CinderTeam team, int count) {
        ItemStack stack = new ItemStack(bannerFor(team), count);
        stack.set(DataComponents.ITEM_NAME, Component.translatable(key(team)).withStyle(team.color));
        stack.set(DataComponents.RARITY, Rarity.UNCOMMON);
        stack.set(DataComponents.CAN_PLACE_ON, new AdventureModePredicate(
                List.of(BlockPredicate.Builder.block().of(CinderRegistry.BANNER_STONE.get()).build()), true));
        return stack;
    }

    public static ItemStack createEnemy(int count) {
        ItemStack stack = new ItemStack(Items.BLACK_BANNER, count);
        stack.set(DataComponents.ITEM_NAME, Component.translatable(ENEMY_KEY).withStyle(ChatFormatting.DARK_GRAY));
        stack.set(DataComponents.RARITY, Rarity.UNCOMMON);
        return stack;
    }

    private static net.minecraft.world.item.Item bannerFor(CinderTeam team) {
        return switch (team) {
            case BLUE -> Items.BLUE_BANNER;
            case RED -> Items.RED_BANNER;
            case LIME -> Items.LIME_BANNER;
            case ORANGE -> Items.ORANGE_BANNER;
        };
    }

    @Nullable
    private static String nameKey(ItemStack stack) {
        return nameKey(stack.get(DataComponents.ITEM_NAME));
    }

    @Nullable
    private static String nameKey(@Nullable Component name) {
        return name != null && name.getContents() instanceof TranslatableContents tc ? tc.getKey() : null;
    }

    /** Team for a team banner item name (e.g. from a placed banner's components), or null. */
    @Nullable
    public static CinderTeam teamOfName(@Nullable Component name) {
        String key = nameKey(name);
        if (key == null) return null;
        for (CinderTeam t : CinderTeam.values()) {
            if (key.equals(key(t))) return t;
        }
        return null;
    }

    /** Team of a team banner stack, or null if it is not a team banner. */
    @Nullable
    public static CinderTeam teamOf(ItemStack stack) {
        if (!(stack.getItem() instanceof BannerItem)) return null;
        String key = nameKey(stack);
        if (key == null) return null;
        for (CinderTeam t : CinderTeam.values()) {
            if (key.equals(key(t))) return t;
        }
        return null;
    }

    /** True for the item name of a team banner or an enemy banner (e.g. a placed banner's components). */
    public static boolean isTeamOrEnemyName(@Nullable Component name) {
        return teamOfName(name) != null || ENEMY_KEY.equals(nameKey(name));
    }

    public static boolean isEnemyBanner(ItemStack stack) {
        return stack.getItem() instanceof BannerItem && ENEMY_KEY.equals(nameKey(stack));
    }

    /** Rebuilds the full components of a team/enemy banner (e.g. for drops of a broken banner). */
    public static ItemStack normalize(ItemStack stack) {
        CinderTeam team = teamOf(stack);
        if (team != null) return create(team, stack.getCount());
        if (isEnemyBanner(stack)) return createEnemy(stack.getCount());
        return stack;
    }
}
