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
    /** The server click, floor flash and HUD countdown share one cue, in game ticks. */
    public static final int FLASH_TICKS = 4;
    /** VR markLook. Hue and edge pattern both encode whether a normal guard or dodge will work. */
    public static final int ORANGE = 0xFF6A1A, PINK = 0xFF5FD0, PURPLE = 0x9A4CFF, CRIMSON = 0xB0001E;
    public static final TelegraphData NONE = new TelegraphData(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public static TelegraphData of(AttackZone z, double y, boolean blockable, boolean certain, long start, long end) {
        int color = certain ? (blockable ? PURPLE : CRIMSON) : (blockable ? ORANGE : PINK);
        return new TelegraphData(z.shape().ordinal() + 1, z.x(), z.z(), y, z.aim(), z.radius(), z.half(), z.width(),
                color, start, end);
    }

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

    /** The last area actually announced, even when a smaller aim correction was not sent. */
    public AttackZone zone() {
        AttackZone.Shape kind = kind();
        return kind == null ? null : new AttackZone(kind, x, z, aim, radius, half, width);
    }

    private AttackZone.Shape kind() {
        return switch (shape) {
            case 1 -> AttackZone.Shape.SECTOR;
            case 2 -> AttackZone.Shape.CIRCLE;
            case 3 -> AttackZone.Shape.LINE;
            default -> null;
        };
    }

    /**
     * Throttle tracking updates only while the whole painted outline stays close. At the far end of
     * a long shot, even a change smaller than 0.04 radians can move the warning a full block.
     */
    public boolean matches(AttackZone next, double floor) {
        if (shape != next.shape().ordinal() + 1 || half != next.half() || width != next.width()
                || Math.abs(y - floor) >= 0.2) return false;
        double turn = Math.abs(AttackZone.angleDiff(aim, next.aim()));
        double shift = Math.hypot(x - next.x(), z - next.z());
        return turn < 0.04 && shift + Math.abs(radius - next.radius()) + turn * radius < 0.2;
    }

    public static double verticalPadding(boolean part) {
        return part ? 3 : 2;
    }

    /** Same open intersection as the server's victim search, including bodies on stairs. */
    public boolean overlapsHeight(double minY, double maxY, double attackerHeight, boolean part) {
        double pad = verticalPadding(part);
        return !none() && maxY > y - pad && minY < y + attackerHeight + pad;
    }

    public boolean covers(double px, double pz, double bodyRadius) {
        AttackZone.Shape kind = kind();
        return kind != null && AttackZone.contains(kind, px - x, pz - z, aim, radius, half, width, bodyRadius);
    }

    /** Dialogue stops the wind-up clock. Resume at the same place and the same fraction of each blow. */
    public TelegraphData delayed(long ticks) {
        if (none() || ticks <= 0) return this;
        return new TelegraphData(shape, x, z, y, aim, radius, half, width, color, start + ticks, end + ticks);
    }

    public float progress(long now, float partialTick) {
        if (none()) return 0;
        if (end <= start) return 1;
        return Math.clamp(((now - start) + partialTick) / (end - start), 0F, 1F);
    }

    /** Final motion starts on the audible cue, even for an unusually long wind-up or a fast combo. */
    public float release(long now, float partialTick) {
        if (none()) return 0;
        return Math.clamp(1F - (end - now - partialTick) / FLASH_TICKS, 0F, 1F);
    }

    public boolean none() {
        return shape == 0;
    }
}
