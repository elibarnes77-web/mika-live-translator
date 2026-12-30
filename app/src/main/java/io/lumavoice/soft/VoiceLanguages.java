package io.lumavoice.soft;

final class VoiceLanguages {
    private VoiceLanguages() {}

    static String normalize(String language) {
        if (language == null || language.isBlank()) return "en";
        String tag = language.trim().replace('_', '-');
        String primary = tag.split("-", 2)[0].toLowerCase();
        String region = tag.contains("-") ? tag.substring(tag.indexOf('-') + 1).split("-", 2)[0].toUpperCase() : "";
        if (primary.equals("yue") || (primary.equals("zh") && (region.equals("HK") || region.equals("MO")))) return "yue";
        if (primary.equals("cmn") || primary.equals("zh")) return "zh";
        if (primary.equals("iw")) return "he";
        if (primary.equals("in")) return "id";
        if (primary.equals("fil")) return "tl";
        if (primary.equals("nb") || primary.equals("nn")) return "no";
        if (primary.equals("lin")) return "ln";
        return primary;
    }

    /** espeak-ng voice name, or null when this espeak build has no voice. */
    static String espeakVoice(String code) {
        switch (code) {
            case "en": return "en-us";
            case "es": return "es-419";
            case "fr": return "fr-fr";
            case "de": return "de";
            case "it": return "it";
            case "pt": return "pt-br";
            case "zh": return "cmn";
            case "yue": return "yue";
            case "ja": return "ja";
            case "ko": return "ko";
            case "ar": return "ar";
            case "hi": return "hi";
            case "ru": return "ru";
            case "nl": return "nl";
            case "pl": return "pl";
            case "tr": return "tr";
            case "vi": return "vi";
            case "id": return "id";
            case "uk": return "uk";
            case "sv": return "sv";
            case "af": return "af";
            case "sq": return "sq";
            case "bn": return "bn";
            case "bg": return "bg";
            case "ca": return "ca";
            case "hr": return "hr";
            case "cs": return "cs";
            case "da": return "da";
            case "eo": return "eo";
            case "et": return "et";
            case "fi": return "fi";
            case "el": return "el";
            case "gu": return "gu";
            case "he": return "he";
            case "hu": return "hu";
            case "is": return "is";
            case "ga": return "ga";
            case "kn": return "kn";
            case "lv": return "lv";
            case "lt": return "lt";
            case "mk": return "mk";
            case "ms": return "ms";
            case "mt": return "mt";
            case "mr": return "mr";
            case "no": return "nb";
            case "fa": return "fa";
            case "ro": return "ro";
            case "sk": return "sk";
            case "sl": return "sl";
            case "sw": return "sw";
            case "ta": return "ta";
            case "te": return "te";
            case "ur": return "ur";
            case "cy": return "cy";
            case "tl": return "tl";
            case "th": return "th";
            case "be": return "be";
            case "gl": return null;
            case "ka": return "ka";
            case "ht": return "ht";
            case "ln": return null;
            default: return null;
        }
    }
}
