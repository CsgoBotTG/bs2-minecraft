package dev.bs2mc.client;

import dev.bs2mc.data.GameFiles;
import dev.bs2mc.data.RObject;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/** Bake sky.js's cylinder or globe and polar caps into one latitude/longitude texture off the render thread. */
record PanoramaImage(int[] pixels, int fog) {
    static final int WIDTH = 2048, HEIGHT = WIDTH / 2;
    // Avoid parsing large maps with no sky. Checked against all original maps in MapPanoramaTest.
    static final Set<Integer> MAPS = Set.of(10, 17, 43, 45, 113, 124, 125, 159, 163, 171, 207, 241, 247, 251,
            291, 326, 328, 329, 332, 343, 353, 356, 362, 369, 370, 392, 397);
    private static final Set<String> NOT_SKY = Set.of("rad2", "rad3", "book02", "firecave", "monster39", "ijigen");
    private static final Set<String> DOME = Set.of("StarlitSky", "CloudySky2", "BlueSky", "64380033_p2_master1200",
            "publicdomainq-0021126ule", "Cave3", "精神世界", "精神世界２", "精神世界３");
    private static final Pattern FLOOR = Pattern.compile("^yuka|water|sea|river|lake|[海水川湖]", Pattern.CASE_INSENSITIVE);

    static String wanted(RObject map) {
        String name = map.s("parallax_name");
        if (!map.b("parallax_show") || name.isBlank() || FLOOR.matcher(name).find() || NOT_SKY.contains(name)) return "";
        return name;
    }

    static String name(GameFiles files, int id) throws IOException {
        if (!MAPS.contains(id)) return "";
        return files.loadData(String.format(Locale.ROOT, "Map%03d", id)) instanceof RObject map ? wanted(map) : "";
    }

    static PanoramaImage load(GameFiles files, int id) throws IOException {
        return load(files, name(files, id));
    }

    // The same source picture can span several maps (e.g. Cave3 on 124 and 125).
    // A match needs no image decode, projection, or texture upload.
    record Selection(String name, PanoramaImage image) {}

    static Selection select(GameFiles files, int id, String resident) throws IOException {
        String name = name(files, id);
        if (name.isEmpty()) return null;
        if (name.equals(resident)) return new Selection(name, null);
        var image = load(files, name);
        return image == null ? null : new Selection(name, image);
    }

    private static PanoramaImage load(GameFiles files, String name) throws IOException {
        if (name.isEmpty()) return null;
        String path = files.find("Graphics/Parallaxes", name, ".png", ".jpg", ".jpeg");
        if (path == null) return null;
        byte[] bytes = files.read(path);
        if (bytes == null) return null;
        // NativeImage.read only accepts PNG. Several skies including Ocean3 are JPEG.
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return null;
            var reader = readers.next();
            try {
                reader.setInput(input);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w < 32 || h < 32 || (long) w * h > 4096L * 2048) return null;
                return bake(name, reader.read(0));
            } finally {
                reader.dispose();
            }
        }
    }

    static PanoramaImage bake(String name, BufferedImage image) {
        var src = new Picture(image).trim();
        boolean dome = DOME.contains(name);
        boolean loopX = src.loops(true), loopY = dome && src.loops(false);
        double aspect = (double) src.height / src.width;
        double reach = Math.tan(Math.toRadians(40)), need = Math.toRadians(124);
        int repeats = Math.max(dome ? 1 : 2, (int) Math.round(Math.TAU * aspect / (2 * reach)));
        if (dome && !loopY) repeats = Math.max(1, (int) (Math.TAU * aspect / need));
        if (!loopX && repeats % 2 != 0) repeats += dome && repeats > 1 ? -1 : 1;
        double tileU = Math.TAU / repeats;
        double tileV = Math.max(tileU * aspect, dome && !loopY ? need : 0);
        // Align the sea/sky boundary of the stock images with the horizontal camera ray.
        // Preserve existing framing for other pictures and differently sized replacements.
        double horizon = switch (name) {
            case "Ocean1" -> src.width == 544 && src.height == 544 ? 244.0 / 544 : .56;
            case "Ocean2" -> src.width == 544 && src.height == 544 ? 248.0 / 544 : .56;
            case "Ocean3" -> src.width == 640 && src.height == 640 ? 283.0 / 640 : .56;
            default -> name.toLowerCase(Locale.ROOT).contains("ocean") ? .56 : .5;
        };
        int edge = Math.max(1, (int) Math.round(src.height * .03));
        int top = src.average(0, edge), bottom = src.average(src.height - edge, edge);
        int fog = dome ? src.average(0, src.height) : src.average((int) Math.round(src.height * horizon) - 2, 4);

        // The mesh starts at north. After sky.js mirrors X, sphere U=0 faces east, cylinder U=0 south.
        double start = dome ? .75 : .5;
        int[] out = new int[WIDTH * HEIGHT];
        double[] sin = new double[WIDTH], cos = new double[WIDTH];
        for (int x = 0; x < WIDTH; x++) {
            double angle = (x + .5) * Math.TAU / WIDTH;
            sin[x] = Math.sin(angle) / tileU;
            cos[x] = Math.cos(angle) / tileV;
        }
        for (int y = 0; y < HEIGHT; y++) {
            double latitude = Math.PI * (.5 - (double) y / (HEIGHT - 1));
            double v = dome ? .5 - latitude / tileV : horizon - Math.tan(latitude) / tileV;
            if (!dome && (v < 0 || v >= 1)) {
                Arrays.fill(out, y * WIDTH, (y + 1) * WIDTH, v < 0 ? top : bottom);
                continue;
            }
            // Crossfade to a flat azimuthal view near each pole to keep the picture from pinching.
            double d = Math.PI / 2 - Math.abs(latitude);
            double t = dome ? Math.clamp((Math.toDegrees(Math.abs(latitude)) - 40) / 18, 0, 1) : 0;
            // Fade the last rows of a cylindrical image to the polar colour. Otherwise
            // uneven clouds end abruptly along a horizontal line above the valley.
            if (!dome) t = Math.clamp(1 - Math.min(v,1-v)/.09,0,1);
            int blend = (int) Math.round(256 * t * t * (3 - 2 * t));
            for (int x = 0; x < WIDTH; x++) {
                int colour = src.sample((start + (x + .5) / WIDTH) * repeats, v, loopX, loopY);
                if (blend > 0) {
                    int cap = dome ? src.sample(.5 + d * sin[x], .5 + d * cos[x], loopX, loopY) : v < .5 ? top : bottom;
                    colour = mix(colour, cap, blend);
                }
                out[y * WIDTH + x] = colour;
            }
        }
        return new PanoramaImage(out, fog);
    }

    private static int mix(int a, int b, int weight) {
        int rb = ((a & 0xFF00FF) * (256 - weight) + (b & 0xFF00FF) * weight) >>> 8;
        int g = ((a & 0x00FF00) * (256 - weight) + (b & 0x00FF00) * weight) >>> 8;
        return 0xFF000000 | (rb & 0xFF00FF) | (g & 0x00FF00);
    }

    private record Picture(int[] data, int stride, int start, int width, int height) {
        Picture(BufferedImage image) {
            this(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()),
                    image.getWidth(), 0, image.getWidth(), image.getHeight());
            for (int i = 0; i < data.length; i++) {
                if (data[i] >>> 24 != 255) data[i] = mix(0x030305, data[i], data[i] >>> 24);
            }
        }

        int sample(double u, double v, boolean loopX, boolean loopY) {
            return data[start + axis(u, width, loopX) + axis(v, height, loopY) * stride];
        }

        private static int axis(double coord, int size, boolean loop) {
            int tile = (int) Math.floor(coord);
            int i = Math.min(size - 1, (int) ((coord - tile) * size));
            return loop || (tile & 1) == 0 ? i : size - 1 - i;
        }

        int average(int y, int rows) {
            long r = 0, g = 0, b = 0;
            for (int j = y; j < y + rows; j++) for (int x = 0; x < width; x++) {
                int c = data[start + j * stride + x];
                r += c >> 16 & 255;
                g += c >> 8 & 255;
                b += c & 255;
            }
            long n = (long) width * rows;
            return 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        }

        Picture trim() {
            int left = border(true, 0, 1), right = border(true, width - 1, -1);
            int top = border(false, 0, 1), bottom = border(false, height - 1, -1);
            return new Picture(data, stride, start + top * stride + left, width - left - right, height - top - bottom);
        }

        private int border(boolean column, int first, int step) {
            double inner = 0;
            for (int i = 9; i <= 13; i++) inner += brightness(column, first + i * step) / 5;
            for (int i = 0; i < 8; i++) {
                double value = brightness(column, first + i * step);
                if (value >= inner * .45 && value <= inner * 1.8 + 30) return i;
            }
            return 8;
        }

        private int pixel(boolean column, int line, int index) {
            return data[start + (column ? line + index * stride : index + line * stride)];
        }

        private double brightness(boolean column, int line) {
            int count = column ? height : width;
            long sum = 0;
            for (int i = 0; i < count; i++) {
                int c = pixel(column, line, i);
                sum += (c >> 16 & 255) + (c >> 8 & 255) + (c & 255);
            }
            return (double) sum / count;
        }

        // Compare the join to ordinary colour changes between neighbouring pixels.
        boolean loops(boolean column) {
            int size = column ? width : height, count = column ? height : width;
            long seam = 0, inner = 0;
            for (int i = 0; i < count; i++) {
                seam += delta(pixel(column, 0, i), pixel(column, size - 1, i));
                inner += delta(pixel(column, size / 2, i), pixel(column, size / 2 + 1, i))
                        + delta(pixel(column, size / 4, i), pixel(column, size / 4 + 1, i));
            }
            return seam < inner + 2L * count;
        }

        private static int delta(int a, int b) {
            return Math.abs((a >> 16 & 255) - (b >> 16 & 255))
                    + Math.abs((a >> 8 & 255) - (b >> 8 & 255)) + Math.abs((a & 255) - (b & 255));
        }
    }
}
