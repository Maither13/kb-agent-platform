package com.kbplatform.common.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lightweight vector math + deterministic character n-gram embedding for offline/mock RAG
 * and BM25-like lexical overlap scoring.
 */
public final class VectorMath {
    public static final int LOCAL_DIM = 128;

    private VectorMath() {}

    public static float[] embedLocal(String text) {
        float[] vec = new float[LOCAL_DIM];
        if (text == null || text.isBlank()) {
            return vec;
        }
        String clean = normalize(text);
        List<String> tokens = extractTokens(clean);
        for (String tok : tokens) {
            int h = fnv1a(tok);
            int idx = Math.floorMod(h, LOCAL_DIM);
            float sign = ((h >>> 16) & 1) == 0 ? 1.0f : -1.0f;
            vec[idx] += sign * (tok.length() >= 2 ? 1.2f : 0.7f);
        }
        return l2Normalize(vec);
    }

    public static float[] l2Normalize(float[] vec) {
        double sum = 0.0;
        for (float v : vec) sum += v * v;
        double norm = Math.sqrt(sum);
        if (norm < 1e-9) return vec;
        for (int i = 0; i < vec.length; i++) {
            vec[i] = (float) (vec[i] / norm);
        }
        return vec;
    }

    public static double cosineSimilarity(float[] a, float[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0, normA = 0.0, normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        return denom < 1e-9 ? 0.0 : Math.max(0.0, dot / denom);
    }

    /**
     * BM25-inspired lexical overlap score in [0, 1] suitable for Chinese/English mixed queries.
     */
    public static double lexicalScore(String query, String doc) {
        if (query == null || doc == null || query.isBlank() || doc.isBlank()) return 0.0;
        String qNorm = normalize(query);
        String dNorm = normalize(doc);
        Set<String> qTokens = new LinkedHashSet<>(extractTokens(qNorm));
        if (qTokens.isEmpty()) return 0.0;

        double hitWeight = 0.0;
        double totalWeight = 0.0;
        for (String tok : qTokens) {
            double w = tok.length() >= 2 ? 1.5 : 0.6;
            totalWeight += w;
            if (dNorm.contains(tok)) {
                int tf = countOccurrences(dNorm, tok);
                double sat = (tf * 1.8) / (tf + 0.8);
                hitWeight += w * Math.min(1.0, sat);
            }
        }
        if (totalWeight < 1e-9) return 0.0;
        double ratio = hitWeight / totalWeight;
        // Boost direct phrase substring matches
        if (qNorm.length() >= 2 && dNorm.contains(qNorm)) {
            ratio = Math.min(1.0, ratio + 0.25);
        }
        return Math.min(1.0, ratio);
    }

    public static List<String> extractTokens(String normalized) {
        List<String> out = new ArrayList<>();
        StringBuilder ascii = new StringBuilder();
        StringBuilder cjk = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (isAsciiWord(ch)) {
                flushCjk(cjk, out);
                ascii.append(ch);
            } else if (isCjk(ch)) {
                flushAscii(ascii, out);
                cjk.append(ch);
            } else {
                flushAscii(ascii, out);
                flushCjk(cjk, out);
            }
        }
        flushAscii(ascii, out);
        flushCjk(cjk, out);
        return out;
    }

    private static void flushAscii(StringBuilder sb, List<String> out) {
        if (sb.length() > 0) {
            String s = sb.toString();
            if (!isStopWord(s)) {
                out.add(s);
            }
            sb.setLength(0);
        }
    }

    private static void flushCjk(StringBuilder sb, List<String> out) {
        int n = sb.length();
        if (n == 0) return;
        String s = sb.toString();
        if (n == 1) {
            out.add(s);
        } else {
            for (int i = 0; i < n; i++) {
                if (!isCjkStop(s.charAt(i))) {
                    out.add(s.substring(i, i + 1));
                }
            }
            for (int i = 0; i < n - 1; i++) {
                out.add(s.substring(i, i + 2));
            }
        }
        sb.setLength(0);
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static boolean isAsciiWord(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-';
    }

    private static boolean isCjk(char ch) {
        return ch >= '\u4e00' && ch <= '\u9fff';
    }

    private static boolean isStopWord(String s) {
        return s.equals("the") || s.equals("is") || s.equals("are") || s.equals("a") || s.equals("of") || s.equals("to");
    }

    private static boolean isCjkStop(char ch) {
        return "的了和是在有我你他她它这那吗呢吧啊就也都与及或".indexOf(ch) >= 0;
    }

    private static int countOccurrences(String text, String sub) {
        int count = 0, idx = 0;
        while ((idx = text.indexOf(sub, idx)) >= 0) {
            count++;
            idx += sub.length();
        }
        return count;
    }

    private static int fnv1a(String s) {
        int hash = 0x811c9dc5;
        for (int i = 0; i < s.length(); i++) {
            hash ^= s.charAt(i);
            hash *= 0x01000193;
        }
        return hash;
    }
}
