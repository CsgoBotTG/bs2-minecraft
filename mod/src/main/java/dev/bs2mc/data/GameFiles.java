package dev.bs2mc.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The player's (or server's) own copy of BLACK SOULS II: a folder with {@code Data/} and {@code Graphics/},
 * or with a {@code Game.rgss3a} archive. The mod reads game files from here at run time; none are packed in the jar.
 *
 * Lookup order for a path such as {@code Graphics/Battlers/12.png} (case is ignored, as on Windows):
 * the archive first (as RGSS3 itself does), then loose files in the game folder, then the RTP folder if there is one
 * (RPG Maker VX Ace's shared pictures, which the game does not ship).
 */
public final class GameFiles {
    private static final String[] SUBFOLDERS = {"Graphics", "Audio", "Data", "Fonts", "Movies"};

    public final Path dir;
    private final Rgss3a archive;
    private final List<Path> rtpRoots;
    private Map<String, Path> loose;                      // lower-case relative path -> file (built on first use)

    private GameFiles(Path dir, Rgss3a archive, List<Path> rtpRoots) {
        this.dir = dir;
        this.archive = archive;
        this.rtpRoots = rtpRoots;
    }

    /**
     * Opens the game in {@code dir} or in a folder right inside it (players often pick the folder above the game).
     * The RTP is taken from {@code rtpDir} if given, else from {@code <game>/RTP} when present.
     *
     * @throws IOException with a message for the player when the folder is not the game
     */
    public static GameFiles open(Path dir, Path rtpDir) throws IOException {
        if (dir == null || !Files.isDirectory(dir)) throw new IOException("BLACK SOULS II folder not found: " + dir);
        List<Path> candidates = new ArrayList<>();
        candidates.add(dir);
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(Files::isDirectory).sorted().forEach(candidates::add);
        }
        for (Path c : candidates) {
            Path arc = null;
            try (Stream<Path> s = Files.list(c)) {
                arc = s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".rgss3a")).findFirst().orElse(null);
            }
            boolean data = Files.isRegularFile(c.resolve("Data").resolve("System.rvdata2"));
            if (!data && arc == null) continue;
            Rgss3a archive = null;
            if (arc != null) {
                try {
                    archive = new Rgss3a(arc);
                } catch (IOException e) {
                    if (!data) throw e;
                }
            }
            if (!data && (archive == null || !archive.has("Data/System.rvdata2")))
                throw new IOException("No game data in " + c);
            List<Path> rtp = new ArrayList<>();
            if (rtpDir != null && Files.isDirectory(rtpDir)) rtp.add(rtpDir);
            else if (Files.isDirectory(c.resolve("RTP"))) rtp.add(c.resolve("RTP"));
            // and the RTP as its installer puts it on Windows (what the game itself reads: animations, sounds, tilesets)
            for (String pf : new String[] {System.getenv("CommonProgramFiles(x86)"), System.getenv("CommonProgramFiles")}) {
                if (pf == null) continue;
                Path sys = Path.of(pf, "Enterbrain", "RGSS3", "RPGVXAce");
                if (Files.isDirectory(sys) && !rtp.contains(sys)) rtp.add(sys);
            }
            return new GameFiles(c.toAbsolutePath().normalize(), archive, rtp);
        }
        throw new IOException("BLACK SOULS II not found in " + dir + " (pick the folder with Game.exe and Data or Game.rgss3a)");
    }

    /** True when the copy has a Game.rgss3a archive. */
    public boolean hasArchive() {
        return archive != null;
    }

    /** True when the file exists in the archive, the game folder or the RTP. */
    public boolean exists(String path) {
        return (archive != null && archive.has(path)) || looseFile(path) != null;
    }

    /** A file's bytes, or null when the game has no such file. */
    public byte[] read(String path) throws IOException {
        if (archive != null) {
            byte[] b = archive.read(path);
            if (b != null) return b;
        }
        Path f = looseFile(path);
        return f == null ? null : Files.readAllBytes(f);
    }

    /**
     * Resolves a name the game stores without extension, e.g. ("Graphics/Battlers", "13-1", ".png", ".jpg")
     * → "Graphics/Battlers/13-1.png". Returns null when no such file exists.
     */
    public String find(String folder, String name, String... extensions) {
        if (name == null || name.isEmpty()) return null;
        String base = folder + "/" + name;
        if (exists(base)) return base;
        for (String ext : extensions) if (exists(base + ext)) return base + ext;
        return null;
    }

    /** Parses {@code Data/<name>.rvdata2}. */
    public Object loadData(String name) throws IOException {
        String path = "Data/" + name + ".rvdata2";
        byte[] b = read(path);
        if (b == null) throw new IOException("Game file not found: " + path);
        return RubyMarshal.load(b);
    }

    /** Paths for Minecraft's sound cache. List only names, leaving audio bytes in the original files. */
    public synchronized Set<String> audioOggPaths() {
        if (loose == null) loose = indexLoose();
        Set<String> names = new HashSet<>();
        for (String path : loose.keySet())
            if (path.startsWith("audio/") && path.endsWith(".ogg")) names.add(path);
        if (archive != null) for (String path : archive.names()) {
            String lower = path.toLowerCase(Locale.ROOT);
            if (lower.startsWith("audio/") && lower.endsWith(".ogg")) names.add(lower);
        }
        return names;
    }

    private synchronized Path looseFile(String path) {
        if (loose == null) loose = indexLoose();
        return loose.get(path.replace('\\', '/').toLowerCase(Locale.ROOT));
    }

    private Map<String, Path> indexLoose() {
        Map<String, Path> index = new HashMap<>();
        List<Path> roots = new ArrayList<>();
        roots.add(dir);
        roots.addAll(rtpRoots);
        for (Path root : roots) {                          // the game folder first: it wins over the RTP
            for (String sub : SUBFOLDERS) {
                Path top = root.resolve(sub);
                if (!Files.isDirectory(top)) continue;
                try (Stream<Path> s = Files.walk(top)) {
                    s.filter(Files::isRegularFile).forEach(f -> {
                        String rel = root.relativize(f).toString().replace('\\', '/').toLowerCase(Locale.ROOT);
                        index.putIfAbsent(rel, f);
                    });
                } catch (IOException ignored) {
                    // an unreadable folder: its files are simply missing
                }
            }
        }
        return index;
    }

    @Override
    public String toString() {
        return "GameFiles[" + dir + (archive != null ? ", " + archive : "") + (rtpRoots.isEmpty() ? "" : ", RTP " + rtpRoots) + "]";
    }
}
