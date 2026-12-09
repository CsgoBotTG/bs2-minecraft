package dev.bs2mc.data;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

/**
 * A tileset of the game (RPG::Tileset in Tilesets.rvdata2): its nine sheets - A1 A2 A3 A4 A5 B C D E, pictures in
 * Graphics/Tilesets ("" where there is none) - and the flags of its 8192 tiles (passage, star, counter...).
 */
public record TilesetData(int id, String name, List<String> sheets, short[] flags) {
    /** The counter flag (VX Ace: a table - its A2 autotile is drawn with legs). */
    public static final int FLAG_COUNTER = 0x80;

    public static List<TilesetData> loadAll(GameFiles files) throws IOException {
        List<TilesetData> list = new ArrayList<>();
        if (files.loadData("Tilesets") instanceof List<?> raw)
            for (Object o : raw) list.add(o instanceof RObject t ? of(t) : null);
        return Collections.unmodifiableList(list);
    }

    static TilesetData of(RObject t) {
        List<String> sheets = new ArrayList<>();
        for (Object o : t.list("tileset_names")) sheets.add(o == null ? "" : o.toString());
        while (sheets.size() < 9) sheets.add("");
        RTable table = t.table("flags");
        short[] flags = table == null ? new short[0] : table.data();
        return new TilesetData(t.i("id"), t.s("name"), List.copyOf(sheets), flags);
    }

    public int flag(int tileId) {
        return tileId >= 0 && tileId < flags.length ? flags[tileId] & 0xFFFF : 0;
    }

    /**
     * The name a sheet's picture gets in the mod's generated resource pack: resource names allow only a-z 0-9 _ - . /,
     * and the game's are often Japanese, so a short hash of the name stands for it.
     */
    public static String sheetKey(String sheet) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-1").digest(sheet.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
