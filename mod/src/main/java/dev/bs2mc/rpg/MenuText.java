package dev.bs2mc.rpg;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;

/** MenuPayload carries plain strings, so resolve only UI keys in the recipient's language. */
enum MenuText {
    EN("en_us"), RU("ru_ru");

    private final Map<String, String> labels;

    MenuText(String code) {
        String path = "/assets/bs2mc/lang/" + code + ".json";
        try (var reader = new InputStreamReader(Objects.requireNonNull(MenuText.class.getResourceAsStream(path), path),
                StandardCharsets.UTF_8)) {
            var entries = new HashMap<String, String>();
            JsonParser.parseReader(reader).getAsJsonObject().entrySet()
                    .forEach(e -> entries.put(e.getKey(), e.getValue().getAsString()));
            labels = Map.copyOf(entries);
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }

    static MenuText forPlayer(ServerPlayer player) {
        return language(player.clientInformation().language());
    }

    static MenuText language(String code) {
        return "ru_ru".equalsIgnoreCase(code) ? RU : EN;
    }

    String get(String key, Object... args) {
        String label = labels.getOrDefault(key, EN.labels.getOrDefault(key, key));
        return args.length == 0 ? label : String.format(Locale.ROOT, label, args);
    }
}
