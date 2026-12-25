package dev.bs2mc.client;

/** The portrait and reader status stay fixed. Only the text and answer rows scroll. */
final class StoryLayout {
    final int[] rows;
    final int height, visible;

    StoryLayout(int textHeight, int portrait, int gap, int lineHeight, int[] lineCounts, int numberHeight, int available) {
        rows = new int[lineCounts.length + 1];
        rows[0] = textHeight == 0 ? 0 : textHeight + gap;
        for (int i = 0; i < lineCounts.length; i++) rows[i + 1] = rows[i] + Math.max(1, lineCounts[i]) * (lineHeight + 1) + 3;
        int content = numberHeight > 0 ? rows[0] + numberHeight : lineCounts.length == 0 ? textHeight : rows[lineCounts.length];
        height = Math.max(portrait, content);
        visible = Math.min(height, Math.max(1, available));
    }

    int clamp(int offset) { return Math.clamp(offset, 0, height - visible); }

    int reveal(int index, int offset) {
        if (index < 0 || index >= rows.length - 1) return clamp(offset);
        int start = Math.max(0, rows[index] - 2);
        return clamp(Math.min(start, Math.max(offset, rows[index + 1] - visible)));
    }

    int choiceAt(double y, int offset) {
        if (y < -2 || y >= visible) return -1;
        double point = y + offset + 2;
        for (int i = 0; i < rows.length - 1; i++) if (point >= rows[i] && point < rows[i + 1]) return i;
        return -1;
    }
}
