package io.lumavoice.soft;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Converts kanji to hiragana so the Japanese espeak voice can read them. */
final class JapaneseReadings {
    private static final Map<String, String> READINGS = new HashMap<>();
    private static int maxSurface = 1;
    private static boolean loaded;

    private JapaneseReadings() {}

    static synchronized void load(File file) throws Exception {
        if (loaded) return;
        if (!file.isFile()) throw new Exception("Japanese readings are missing.");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0 || tab == line.length() - 1) continue;
                String surface = line.substring(0, tab);
                String reading = line.substring(tab + 1);
                if (!READINGS.containsKey(surface)) READINGS.put(surface, reading);
                if (surface.length() > maxSurface) maxSurface = surface.length();
            }
        }
        loaded = true;
    }

    static String toHiragana(String text) {
        if (text == null || text.isEmpty() || !loaded) return text;
        StringBuilder out = new StringBuilder(text.length() * 2);
        int i = 0;
        while (i < text.length()) {
            char ch = text.charAt(i);
            if (!isKanji(ch)) {
                out.append(ch);
                i++;
                continue;
            }
            int limit = Math.min(text.length(), i + maxSurface);
            String match = null;
            int matchLen = 0;
            for (int end = limit; end > i; end--) {
                String piece = text.substring(i, end);
                String reading = READINGS.get(piece);
                if (reading != null) {
                    match = reading;
                    matchLen = piece.length();
                    break;
                }
            }
            if (match != null) {
                out.append(match);
                i += matchLen;
            } else {
                out.append(ch);
                i++;
            }
        }
        return out.toString();
    }

    private static boolean isKanji(char ch) {
        return ch >= 0x3400 && ch <= 0x9FFF;
    }
}
