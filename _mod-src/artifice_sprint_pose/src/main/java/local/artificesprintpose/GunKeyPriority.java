package local.artificesprintpose;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import io.redspace.irons_artifice.client.Keybinds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

/**
 * With a gun in the main hand, a key shared between a gun keybind (Iron's attachment key / reload) and other
 * mods' keybinds only triggers the gun keybind (e.g. G no longer opens Curios after the keybinds were reset).
 * Vanilla keybinds are never suppressed, and releasing a key always reaches every keybind.
 */
public final class GunKeyPriority {
    private static Set<KeyMapping> vanillaKeys;

    private GunKeyPriority() {}

    private static boolean active() {
        // the player check comes first: the config is only guaranteed to be loaded in a world
        return SprintPoseState.isPlayingWithGun() && SprintPoseConfig.GUN_KEY_PRIORITY.get();
    }

    private static boolean isGunKey(KeyMapping key) {
        return key == Keybinds.OPEN_MODIFIER_MENU || key == Keybinds.RELOAD;
    }

    /** The keybinds that may react to a key press, out of all keybinds bound to that key. */
    public static List<KeyMapping> filterPressed(List<KeyMapping> bound) {
        if (bound.size() < 2 || !active() || bound.stream().noneMatch(GunKeyPriority::isGunKey)) return bound;
        List<KeyMapping> result = new ArrayList<>(bound.size());
        for (KeyMapping key : bound) {
            if (isGunKey(key) || isVanilla(key)) result.add(key);
        }
        return result;
    }

    /** True if this keybind must not be pressed because a gun keybind uses the same key. */
    public static boolean isSuppressed(KeyMapping key) {
        return active() && !isGunKey(key) && !isVanilla(key)
                && (sharesKey(key, Keybinds.OPEN_MODIFIER_MENU) || sharesKey(key, Keybinds.RELOAD));
    }

    private static boolean sharesKey(KeyMapping key, KeyMapping gunKey) {
        return key.getKey().equals(gunKey.getKey()) && key.getKeyModifier() == gunKey.getKeyModifier();
    }

    private static boolean isVanilla(KeyMapping key) {
        if (vanillaKeys == null) vanillaKeys = collectVanillaKeys(Minecraft.getInstance().options);
        return vanillaKeys.contains(key);
    }

    /** Every public keybind field of Options; Options.keyMappings is skipped, it also holds the mod keybinds. */
    private static Set<KeyMapping> collectVanillaKeys(Options options) {
        Set<KeyMapping> keys = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Field field : Options.class.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || Modifier.isStatic(field.getModifiers())
                    || field.getName().equals("keyMappings")) continue;
            try {
                Object value = KeyMapping.class.isAssignableFrom(field.getType()) || field.getType() == KeyMapping[].class
                        ? field.get(options) : null;
                if (value instanceof KeyMapping key) keys.add(key);
                else if (value instanceof KeyMapping[] array) Collections.addAll(keys, array);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return keys;
    }
}
