package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server -> client: current game points in HUD order (Blue, Red, Lime, Orange). */
public record ScoresPayload(int blue, int red, int lime, int orange) implements CustomPacketPayload {
    public static final Type<ScoresPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "scores"));

    public static final StreamCodec<ByteBuf, ScoresPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ScoresPayload::blue,
            ByteBufCodecs.VAR_INT, ScoresPayload::red,
            ByteBufCodecs.VAR_INT, ScoresPayload::lime,
            ByteBufCodecs.VAR_INT, ScoresPayload::orange,
            ScoresPayload::new);

    public int get(CinderTeam team) {
        return switch (team) {
            case BLUE -> blue;
            case RED -> red;
            case LIME -> lime;
            case ORANGE -> orange;
        };
    }

    /** Last scores received from the server; null when not connected to a Cinder server. */
    public static volatile ScoresPayload clientScores;

    public static void handle(ScoresPayload payload, IPayloadContext context) {
        clientScores = payload;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
