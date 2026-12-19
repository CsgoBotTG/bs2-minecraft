package dev.bs2mc.story;

import dev.bs2mc.story.StoryData.Cmd;
import java.util.List;

/** Only the S23 branches which restore speed (CE46) or die from a fall (CE53, CE11).
 *  80/e14 and 152/e71 also ask CE77 about the ring, for dialogue. */
final class PlaytestFall {
    private PlaytestFall() {}

    static boolean matches(List<Cmd> list, int index) {
        int check = index - 1;
        if (check >= 0 && list.get(check).code() == 242) check--; // 1/e72 fades the BGM
        if (check < 0 || !calls(list.get(check), 77)) return false;
        int depth = list.get(index).indent();
        int otherwise = index + 1;
        while (otherwise < list.size() && list.get(otherwise).indent() > depth) otherwise++;
        if (otherwise >= list.size() || list.get(otherwise).code() != 411 || otherwise < index + 3
                || !calls(list.get(otherwise - 2), 46)) return false;
        int end = otherwise + 1;
        while (end < list.size() && list.get(end).indent() > depth) end++;
        return end < list.size() && list.get(end).code() == 412 && end >= otherwise + 4
                && calls(list.get(end - 3), 53) && calls(list.get(end - 2), 11);
    }

    private static boolean calls(Cmd cmd, int id) {
        return cmd.code() == 117 && cmd.i(0) == id;
    }
}
