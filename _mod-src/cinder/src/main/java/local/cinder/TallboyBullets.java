package local.cinder;

import io.redspace.irons_artifice.api.BulletImpactEvent;
import io.redspace.irons_artifice.entity.Bullet;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;

/** Bullets that only hit the stilts of a Tallboy end there, without impact effects. Only touched when Iron's Artifice is loaded. */
final class TallboyBullets {
    private TallboyBullets() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, TallboyBullets::onImpact);
    }

    private static void onImpact(BulletImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof TallboyEntity tallboy)) return;
        Bullet bullet = event.getBullet();
        if (tallboy.shotHitsRider(bullet.position(), bullet.getDeltaMovement())) return;
        event.setCanceled(true);
        event.setHitState(Bullet.HitState.DISCARD);
        tallboy.clang(hit.getLocation());
    }
}
