package incursion;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class Payloads {
    private Payloads() {}

    /** Client to server. action: 0 equip, 1 start (a = crisis or -1), 2 stop, 3 replay. */
    public record Action(int action, int a, int b) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("incursion", "action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(
            (buf, v) -> { buf.writeInt(v.action); buf.writeInt(v.a); buf.writeInt(v.b); },
            buf -> new Action(buf.readInt(), buf.readInt(), buf.readInt()));
        @Override public Type<Action> type() { return TYPE; }
    }

    /** Server to client. open = show the device screen. */
    public record Status(boolean open, boolean active, int stage, int outcome, int crisis, int sealed, int total,
                         int seconds, int overload, int cooldown, int a, int b, boolean controller) implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("incursion", "status"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.of(
            (buf, v) -> {
                buf.writeBoolean(v.open); buf.writeBoolean(v.active);
                for (int i : new int[]{v.stage, v.outcome, v.crisis, v.sealed, v.total, v.seconds, v.overload, v.cooldown, v.a, v.b}) buf.writeInt(i);
                buf.writeBoolean(v.controller);
            },
            buf -> new Status(buf.readBoolean(), buf.readBoolean(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean()));
        @Override public Type<Status> type() { return TYPE; }
    }
}
