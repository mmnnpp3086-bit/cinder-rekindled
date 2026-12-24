package local.cinderarms;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client -> Server: Abzug der Gerät 06. Nur was passiert ist, nie wie weit aufgeladen wurde; die Zeit misst der Server (ChargeShot). */
public record ChargeInputPayload(Action action, int sequence, Vec3 direction) implements CustomPacketPayload {
    public enum Action { START, RELEASE, ABORT }

    public static final Type<ChargeInputPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "charge_input"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChargeInputPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeEnum(p.action());
                buf.writeVarInt(p.sequence());
                if (p.action() == Action.RELEASE) buf.writeVec3(p.direction());
            },
            buf -> {
                Action action = buf.readEnum(Action.class);
                int sequence = buf.readVarInt();
                return new ChargeInputPayload(action, sequence, action == Action.RELEASE ? buf.readVec3() : Vec3.ZERO);
            });

    public static void handle(ChargeInputPayload p, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        switch (p.action()) {
            case START -> ChargeShot.start(player, p.sequence());
            case RELEASE -> ChargeShot.release(player, p.direction());
            case ABORT -> ChargeShot.abort(player);
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
