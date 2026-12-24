package local.cinderarms;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -> Client: jemand lädt seine Gerät 06 auf, hat geschossen oder abgebrochen.
 * elapsed: bisherige Zeit, bei FIRED die gewertete. position: für den Ton, wenn der Schütze zu weit weg ist, um als Figur da zu sein.
 * An den Schützen selbst geht nur, was er nicht schon weiß: ABORTED vom Server (sequence: welches) und Schüsse ohne Aufladen.
 */
public record ChargeStatePayload(int entity, long gun, int sequence, State state, int elapsed, Vec3 position) implements CustomPacketPayload {
    public enum State { CHARGING, FIRED, ABORTED }

    public static final Type<ChargeStatePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "charge_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChargeStatePayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.entity());
                buf.writeLong(p.gun());
                buf.writeVarInt(p.sequence());
                buf.writeEnum(p.state());
                buf.writeVarInt(p.elapsed());
                buf.writeVec3(p.position());
            },
            buf -> new ChargeStatePayload(buf.readVarInt(), buf.readLong(), buf.readVarInt(), buf.readEnum(State.class), buf.readVarInt(), buf.readVec3()));

    public static void handle(ChargeStatePayload p, IPayloadContext context) {
        context.enqueueWork(() -> local.cinderarms.client.ChargeVisuals.receive(p));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
