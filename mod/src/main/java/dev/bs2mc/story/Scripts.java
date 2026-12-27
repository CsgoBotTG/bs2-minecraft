package dev.bs2mc.story;

import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The game's Ruby lines in its events (Script, 355) the mod understands - each line on its own; the rest are passed
 * over. The bonfire travel list (Scene_ShortMove) is the server's (StoryRunner): here, what only changes the story.
 */
final class Scripts {
    private static final Pattern NAME_COPY = Pattern.compile("\\$game_actors\\[(\\d+)\\]\\.name\\s*=\\s*\\$game_actors\\[(\\d+)\\]\\.name");
    private static final Pattern NAME_SET = Pattern.compile("\\$game_actors\\[(\\d+)\\]\\.name\\s*=\\s*\"([^\"]*)\"");
    private static final Pattern SPIRIT = Pattern.compile("\\$game_party\\.(add|remove)_spirit\\((\\d+)\\)");

    private Scripts() {}

    /** Runs what it knows of {@code code}; returns null (nothing to wait on). */
    static BooleanSupplier run(StoryState s, String code) {
        for (String line : code.split("\\n")) {
            if (line.trim().equals("$game_party.steps = 0")) {
                s.resetSteps();
                if (s.flag("stealth.reset") != null) s.setFlag("stealth.reset", null);
                continue;
            }
            if (line.trim().equals("reset_stealth")) {
                // This resets Game_Player's detection timer, not the story switch
                // still used by CE49 and by alternate event pages.
                if (s.sw(72) && s.flag("stealth.reset") == null) s.setFlag("stealth.reset", "1");
                continue;
            }
            Matcher m = NAME_COPY.matcher(line);
            if (m.find()) {
                int to = Integer.parseInt(m.group(1)), from = Integer.parseInt(m.group(2));
                String name = s.name(from);
                s.setName(to, name != null ? name : StoryData.actorName(from));
                continue;
            }
            m = NAME_SET.matcher(line);
            if (m.find()) { s.setName(Integer.parseInt(m.group(1)), m.group(2)); continue; }
            m = SPIRIT.matcher(line);
            while (m.find()) {                                   // (the spirits the party carries: kept as the story counts them)
                int id = Integer.parseInt(m.group(2));
                if (m.group(1).equals("add")) { if (s.count('s', id) == 0) s.add('s', id, 1); }
                else s.add('s', id, -s.count('s', id));
            }
        }
        return null;
    }
}
