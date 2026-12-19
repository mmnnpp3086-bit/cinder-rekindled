package local.cinder;

import io.wispforest.accessories.api.DropRule;
import io.wispforest.accessories.api.events.OnDropCallback;

/** Nur geladen wenn Accessories installiert ist. */
final class InsuranceAccessories {
    private InsuranceAccessories() {}

    static void register() {
        OnDropCallback.EVENT.register((rule, stack, reference, source) ->
                Insurance.isInsured(stack) ? DropRule.KEEP : rule);
    }
}
