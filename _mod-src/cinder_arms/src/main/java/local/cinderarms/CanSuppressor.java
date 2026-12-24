package local.cinderarms;

import io.redspace.irons_artifice.item.AttachmentMap;
import io.redspace.irons_artifice.modifier.modifiers.SuppressorAttachmentModifier;
import io.redspace.irons_artifice.registry.DataComponentRegistry;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.resources.ResourceLocation;

/**
 * Can: Schalldämpfer aus einer Energy-Drink-Dose. Wirkt durch die Vererbung genau wie Iron's Suppressor (auch Tempo, Sounds, Avtomat-Sperre).
 * Mehr Verschleiß (+3 statt +1) steht in qs_arms_tweaks GunDurability.
 */
public final class CanSuppressor extends SuppressorAttachmentModifier {
    /** Muss "suppressor" enthalten, daran erkennt GunSounds.hasSuppressor den Schalldämpfer. */
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "can_suppressor");

    @Override
    public Optional<DataComponentPatch> getPatch() {
        return Optional.of(DataComponentPatch.builder()
                .set(DataComponentRegistry.ATTACHMENT.get(), new AttachmentMap(Map.of("attachment_muzzle", ID)))
                .build());
    }
}
