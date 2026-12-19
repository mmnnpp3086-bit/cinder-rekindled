package local.cinder;

import net.neoforged.neoforge.common.NeoForge;
import top.theillusivec4.curios.api.event.DropRulesEvent;
import top.theillusivec4.curios.api.type.capability.ICurio;

/** Nur geladen wenn Curios installiert ist. */
final class InsuranceCurios {
    private InsuranceCurios() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(InsuranceCurios::onDropRules);
    }

    private static void onDropRules(DropRulesEvent event) {
        event.addOverride(Insurance::isInsured, ICurio.DropRule.ALWAYS_KEEP);
    }
}
