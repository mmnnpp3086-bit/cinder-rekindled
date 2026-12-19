package local.regennodes;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class RegenConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue ORE_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue ORE_MINES_BEFORE_DEPLETED;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("ores");
        ORE_COOLDOWN_SECONDS = b.comment("Seconds a depleted ore stays stone/deepslate/netherrack before it regenerates.",
                        "Note: the timer only runs while the chunk is loaded.")
                .defineInRange("cooldownSeconds", 60, 1, 86400);
        ORE_MINES_BEFORE_DEPLETED = b.comment("How often a regenerating ore can be mined in survival/adventure before it is depleted.")
                .defineInRange("minesBeforeDepleted", 3, 1, RegenOreBlock.MAX_MINES);
        b.pop();
        SPEC = b.build();
    }

    private RegenConfig() {}

    public static int oreCooldownTicks() {
        return ORE_COOLDOWN_SECONDS.get() * 20;
    }

    public static int oreMinesBeforeDepleted() {
        return ORE_MINES_BEFORE_DEPLETED.get();
    }
}
