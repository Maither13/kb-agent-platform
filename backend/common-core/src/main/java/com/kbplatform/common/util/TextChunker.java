package com.kbplatform.common.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits documents into semantic paragraph/heading chunks with configurable size and overlap.
 */
public final class TextChunker {
    private TextChunker() {}

    public record ChunkSegment(int chunkIndex, int pageNo, String heading, String content, int tokenCount) {}

    public static List<ChunkSegment> split(String fullText, int chunkSize, int overlap) {
        if (fullText == null || fullText.isBlank()) {
            return List.of();
        }
        int target = Math.max(200, Math.min(chunkSize, 1500));
        int ov = Math.max(0, Math.min(overlap, target / 2));

        String[] rawLines = fullText.replace("\r\n", "\n").split("\n");
        List<ChunkSegment> result = new ArrayList<>();
        String currentHeading = "";
        int currentPage = 1;
        StringBuilder buf = new StringBuilder();
        int idx = 0;

        for (String line : rawLines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("\f")) {
                currentPage++;
                trimmed = trimmed.substring(1).trim();
            }
            if (trimmed.isEmpty()) {
                if (buf.length() > 0 && buf.charAt(buf.length() - 1) != '\n') {
                    buf.append("\n");
                }
                continue;
            }
            if (trimmed.startsWith("#")) {
                if (buf.length() >= target / 3) {
                    result.add(makeSegment(idx++, currentPage, currentHeading, buf.toString().trim()));
                    buf.setLength(0);
                }
                currentHeading = trimmed.replaceFirst("^#+\\s*", "").trim();
            }
            if (buf.length() + trimmed.length() + 1 > target && buf.length() > 0) {
                String emitted = buf.toString().trim();
                result.add(makeSegment(idx++, currentPage, currentHeading, emitted));
                String tail = ov > 0 && emitted.length() > ov ? emitted.substring(emitted.length() - ov) : "";
                buf.setLength(0);
                if (!tail.isBlank()) {
                    buf.append(tail).append("\n");
                }
            }
            if (trimmed.length() > target) {
                int pos = 0;
                while (pos < trimmed.length()) {
                    int end = Math.min(trimmed.length(), pos + target);
                    String slice = trimmed.substring(pos, end);
                    result.add(makeSegment(idx++, currentPage, currentHeading, slice));
                    if (end == trimmed.length()) break;
                    pos = Math.max(pos + 1, end - ov);
                }
            } else {
                buf.append(trimmed).append("\n");
            }
        }
        String last = buf.toString().trim();
        if (!last.isEmpty()) {
            result.add(makeSegment(idx, currentPage, currentHeading, last));
        }
        return result;
    }

    private static ChunkSegment makeSegment(int index, int pageNo, String heading, String content) {
        int estTokens = Math.max(1, (int) Math.ceil(content.length() * 0.7));
        return new ChunkSegment(index, pageNo, heading, content, estTokens);
    }
}
