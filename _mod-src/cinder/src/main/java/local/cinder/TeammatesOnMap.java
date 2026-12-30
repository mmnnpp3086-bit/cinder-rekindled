package local.cinder;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import xaero.map.radar.tracker.system.IPlayerTrackerSystem;
import xaero.map.radar.tracker.system.ITrackedPlayerReader;

import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** {@link Teammates} for Xaero's world map. */
public final class TeammatesOnMap implements IPlayerTrackerSystem<Teammates.Entry>, ITrackedPlayerReader<Teammates.Entry> {
    public static final List<IPlayerTrackerSystem<?>> SYSTEMS = List.of(new TeammatesOnMap());

    private TeammatesOnMap() {}

    @Override
    public ITrackedPlayerReader<Teammates.Entry> getReader() {
        return this;
    }

    @Override
    public Iterator<Teammates.Entry> getTrackedPlayerIterator() {
        return Teammates.client.iterator();
    }

    @Override
    public UUID getId(Teammates.Entry player) {
        return player.id();
    }

    @Override
    public double getX(Teammates.Entry player) {
        return player.pos().getX() + .5;
    }

    @Override
    public double getY(Teammates.Entry player) {
        return player.pos().getY();
    }

    @Override
    public double getZ(Teammates.Entry player) {
        return player.pos().getZ() + .5;
    }

    @Override
    public ResourceKey<Level> getDimension(Teammates.Entry player) {
        return ResourceKey.create(Registries.DIMENSION, player.dimension());
    }
}
