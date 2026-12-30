package io.lumavoice.soft;

import java.text.Normalizer;

/** Keeps Kokoro vocabulary phones and repairs espeak symbols the model cannot read. */
final class PhonemeNormalizer {
    private static final String VOCAB = "_;:,.!?__—…\"()“” ̃ʣʥʦʨᵝꭧAI_____O_Q_ST__W_Yᵊabcdef_hijklmnopqrstuvwxyzɑɐɒæ__βɔɕç_ɖðʤə_ɚɛɜ__ɟ_ɡ______ɥ_ɨɪʝ______ɯɰŋɳɲɴø_ɸθœ__ɹ_ɾɻ_ʁɽʂʃʈʧ_ʊʋ_ʌɣɤ_χʎ___ʒʔ_______ˈˌː___ʰ_ʲ____↓_→↗↘___ᵻ";

    private PhonemeNormalizer() {}

    static String normalize(String ipa) {
        if (ipa == null || ipa.isEmpty()) return "";
        String decomposed = Normalizer.normalize(ipa, Normalizer.Form.NFD);
        StringBuilder mapped = new StringBuilder(decomposed.length());
        for (int i = 0; i < decomposed.length(); i++) {
            char ch = decomposed.charAt(i);
            switch (ch) {
                case 'ʑ': mapped.append('ʒ'); break;
                case 'ʐ': mapped.append('ɻ'); break;
                case 'ħ': mapped.append('h'); break;
                case 'ä': mapped.append('a'); break;
                case 'ɫ': mapped.append('l'); break;
                case 'ʱ': mapped.append('ʰ'); break;
                case '\u031E': break; // lowered mark used by Japanese espeak
                case '\u032A': break; // dental mark
                case '\u032F': break; // non-syllabic mark
                default: mapped.append(ch);
            }
        }
        StringBuilder out = new StringBuilder(mapped.length());
        for (int i = 0; i < mapped.length(); i++) {
            char ch = mapped.charAt(i);
            if (VOCAB.indexOf(ch) > 0) out.append(ch);
        }
        return out.toString();
    }
}
