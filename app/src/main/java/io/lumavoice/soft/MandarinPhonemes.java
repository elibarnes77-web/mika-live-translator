package io.lumavoice.soft;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * espeak Mandarin IPA drops the tone contour. Mnemonics keep Chao digits, which
 * this maps onto the tone arrows Kokoro v1.0 was trained with.
 */
final class MandarinPhonemes {
    private static final Pattern TONE = Pattern.compile("^(.*?)([0-9]+)$");
    private static final Map<String, String> BASE = new HashMap<>();
    private static boolean loaded;

    private MandarinPhonemes() {}

    static synchronized void load(File file) throws Exception {
        if (loaded) return;
        if (!file.isFile()) throw new Exception("Mandarin pronunciation map is missing.");
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0 || tab == line.length() - 1) continue;
                BASE.put(line.substring(0, tab), line.substring(tab + 1));
            }
        }
        loaded = true;
    }

    static String fromMnemonics(String tokens) {
        if (tokens == null || tokens.isEmpty()) return "";
        StringBuilder out = new StringBuilder(tokens.length() * 2);
        String[] parts = tokens.split("[|\\s]+");
        for (String raw : parts) {
            if (raw.isEmpty() || raw.charAt(0) == '_') continue;
            Matcher matcher = TONE.matcher(raw);
            String base = raw;
            String tone = "";
            if (matcher.matches()) {
                base = matcher.group(1);
                tone = matcher.group(2);
            }
            String ipa = BASE.get(base);
            if (ipa == null) ipa = fallback(base);
            if (ipa.isEmpty()) continue;
            if (out.length() > 0 && needsSpace(out, ipa)) out.append(' ');
            out.append(ipa);
            String arrow = arrow(tone);
            if (!arrow.isEmpty()) out.append(arrow);
        }
        return out.toString().trim();
    }

    private static boolean needsSpace(StringBuilder out, String ipa) {
        char prev = out.charAt(out.length() - 1);
        return prev != ' ' && prev != '↓' && prev != '→' && prev != '↗' && prev != '↘' && !ipa.isEmpty();
    }

    private static String arrow(String tone) {
        if (tone.isEmpty()) return "";
        switch (tone) {
            case "55": return "→";
            case "35": return "↗";
            case "214":
            case "21":
            case "213": return "↓";
            case "51":
            case "53": return "↘";
            default: return "";
        }
    }

    private static String fallback(String base) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < base.length(); i++) {
            char ch = base.charAt(i);
            if (ch == '\'') out.append('ˈ');
            else if (ch == ',' ) out.append('ˌ');
            else if ((ch >= 'a' && ch <= 'z') || ch == ' ') out.append(ch);
        }
        return out.toString();
    }
}
