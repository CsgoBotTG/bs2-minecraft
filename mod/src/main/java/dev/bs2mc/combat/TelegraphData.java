package dev.bs2mc.combat;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;

/**
 * The area of a blow being wound up, as clients need it to draw it on the floor: which shape, where (world blocks),
 * how big, what colour, and the game ticks the wind-up began ({@code start}) and the blow lands ({@code end}).
 *
 * @param shape 0 none, 1 fan, 2 circle, 3 line (AttackZone.Shape ordinal + 1)
 */
public record TelegraphData(int shape, double x, double z, double y, double aim, double radius, double half, double width,
                            int color, long start, long end) {
    public static final TelegraphData NONE = new TelegraphData(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public static final StreamCodec<RegistryFriendlyByteBuf, TelegraphData> STREAM_CODEC = StreamCodec.of(
            (buf, t) -> {
                buf.writeByte(t.shape);
                if (t.shape == 0) return;
                buf.writeDouble(t.x);
                buf.writeDouble(t.z);
                buf.writeDouble(t.y);
                buf.writeFloat((float) t.aim);
                buf.writeFloat((float) t.radius);
                buf.writeFloat((float) t.half);
                buf.writeFloat((float) t.width);
                buf.writeInt(t.color);
                buf.writeLong(t.start);
                buf.writeLong(t.end);
            },
            buf -> {
                int shape = buf.readByte();
                if (shape == 0) return NONE;
                return new TelegraphData(shape, buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readLong(), buf.readLong());
            });

    /**
     * How Minecraft copies it from the server's entity to the clients' (an entity data serializer). Registered in
     * {@code Bs2Mc} (NeoForge's registry of them), so both sides agree on its number.
     */
    public static final EntityDataSerializer<TelegraphData> SERIALIZER = EntityDataSerializer.forValueType(STREAM_CODEC);

    /** Several areas at once (a boss's move: a cross of lines, a rain of blasts...), each with its own landing tick. */
    public static final EntityDataSerializer<java.util.List<TelegraphData>> LIST_SERIALIZER =
            EntityDataSerializer.forValueType(STREAM_CODEC.apply(net.minecraft.network.codec.ByteBufCodecs.list(64)));

    public boolean covers(double px, double pz, double bodyRadius) {
        AttackZone.Shape kind = switch (shape) {
            case 1 -> AttackZone.Shape.SECTOR;
            case 2 -> AttackZone.Shape.CIRCLE;
            case 3 -> AttackZone.Shape.LINE;
            default -> null;
        };
        return kind != null && new AttackZone(kind, x, z, aim, radius, half, width).contains(px, pz, bodyRadius);
    }

    public boolean none() {
        return shape == 0;
    }
}
