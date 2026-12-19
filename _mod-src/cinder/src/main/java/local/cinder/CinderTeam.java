package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.scores.PlayerTeam;

import javax.annotation.Nullable;

/** The four gamemode teams. Declaration order = order on the score HUD (Blue | Red | Lime | Orange). */
public enum CinderTeam {
    BLUE("Blue", ChatFormatting.BLUE),
    RED("Red", ChatFormatting.RED),
    LIME("Lime", ChatFormatting.GREEN),
    ORANGE("Orange", ChatFormatting.GOLD);

    /** Scoreboard team name, also the score holder name in the points objective. */
    public final String teamName;
    public final ChatFormatting color;

    CinderTeam(String teamName, ChatFormatting color) {
        this.teamName = teamName;
        this.color = color;
    }

    /** Registry path of this team's waystone, e.g. {@code lime_waystone}. */
    public String waystoneId() {
        return name().toLowerCase(java.util.Locale.ROOT) + "_waystone";
    }

    /** Registry path of this team's portstone, e.g. {@code lime_portstone}. */
    public String portstoneId() {
        return name().toLowerCase(java.util.Locale.ROOT) + "_portstone";
    }

    @Nullable
    public static CinderTeam byTeamName(@Nullable String name) {
        if (name == null) return null;
        for (CinderTeam t : values()) {
            if (t.teamName.equalsIgnoreCase(name)) return t;
        }
        return null;
    }

    /** Banner colour of this team. */
    public DyeColor dyeColor() {
        return switch (this) {
            case BLUE -> DyeColor.BLUE;
            case RED -> DyeColor.RED;
            case LIME -> DyeColor.LIME;
            case ORANGE -> DyeColor.ORANGE;
        };
    }

    @Nullable
    public static CinderTeam byDyeColor(DyeColor color) {
        for (CinderTeam t : values()) {
            if (t.dyeColor() == color) return t;
        }
        return null;
    }

    @Nullable
    public static CinderTeam of(@Nullable Player player) {
        if (player == null) return null;
        PlayerTeam team = player.getTeam();
        return team == null ? null : byTeamName(team.getName());
    }
}
