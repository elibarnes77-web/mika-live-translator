// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.*;

/** Language dispatch for the convertLang JNI entry point. No Android TTS fallback. */
final class LanguagePhones {
    private LanguagePhones() {}
    private static native String raw(String phrase, String voice);
    private static final Pattern MARKS=Pattern.compile("(?<![0-9])[,;:.!?…—]+|[,;:.!?…—]+(?![0-9])");
    private static final Pattern LANGTAG=Pattern.compile("\\([a-z]{2,3}(?:-[a-z0-9]+)*\\)");

    static String language(String tag){
        if(tag==null) throw new IllegalArgumentException("A language code is required");
        String full=tag.trim().toLowerCase(Locale.ROOT).replace('_','-');
        String id=full.split("-",2)[0];
        switch(id){
            case "en": case "eng": return "en";
            case "yue": case "cantonese": return "yue";
            case "cmn": case "zho": case "zh":
                if(full.contains("-yue")||full.endsWith("-hk")||full.endsWith("-mo"))return "yue";
                return "zh";
            case "ja": case "jpn": return "ja";
            case "es": case "spa":
                return full.matches("es-(419|mx|ar|co|cl|ve|us|pe|ec|uy|bo|cr|cu|do|gt|hn|ni|pa|pr|py|sv)")?"es-419":"es";
            case "fr": case "fra": return "fr";
            case "pt": case "por": return full.endsWith("-pt")?"pt-pt":"pt-br";
            case "ru": case "rus": return "ru";
            case "it": case "ita": return "it";
            case "de": case "deu": return "de";
            case "hi": case "hin": return "hi";
            case "ar": case "ara": return "ar";
            case "ko": case "kor": return "ko";
            case "sw": case "swa": return "sw";
            case "ln": case "lin": return "ln";
            case "kg": case "kon": return "kg";
            case "lua": case "tshiluba": return "lua"; // lu means Luba-Katanga
            case "nb": case "nn": case "no": case "nor": return "no";
            case "tr": case "pl": case "ca": case "nl": case "sv": case "id": case "fi": case "vi":
            case "he": case "uk": case "el": case "ms": case "cs": case "ro": case "da": case "hu":
            case "ta": case "th": case "ur": case "hr": case "bg": case "lt": case "ml": case "cy":
            case "sk": case "fa": case "lv": case "bn": case "sr": case "az": case "sl": case "kn":
            case "et": case "mk": case "is": case "hy": case "ne": case "bs": case "kk": case "sq":
            case "mr": case "pa": case "si": case "af": case "ka": case "be": case "sd": case "gu":
            case "am": case "uz": case "ht": case "lb": case "my": case "ba":
                return id;
            default: throw new IllegalArgumentException("Unsupported speech language: "+tag);
        }
    }

    static String clean(String s){
        return Normalizer.normalize(s,Normalizer.Form.NFC)
          .replace('。','.').replace('｡','.').replace('！','!').replace('？','?').replace('؟','?').replace('।','.')
          .replace('，',',').replace('、',',').replace('،',',').replace('؛',';').replace('：',':').replace('；',';')
          .replace('’','\'').replace('‘','\'').replace('–','—').replace("¿","").replace("¡","")
          .replaceAll("[^\\p{L}\\p{M}\\p{N}\\s;:,.!?…—'$€£%/&@+\\-=#]"," ")
          .replaceAll("[\\t\\r ]+"," ").trim();
    }

    // Called from native. Paths name the private directory containing espeak-ng-data.
    static String convert(String phrase,String requested,String path)throws IOException{
        String code=language(requested);
        if(code.equals("en"))return Speech.convert(phrase);
        String text=clean(phrase);
        if(text.length()>4096)throw new IOException("Send one short phrase at a time.");
        File root=new File(path);
        if(root.getName().equals("espeak-ng-data") && root.getParentFile()!=null)root=root.getParentFile();
        Matcher m=MARKS.matcher(text);
        StringBuilder result=new StringBuilder();
        int at=0;
        while(m.find()){
            part(result,text.substring(at,m.start()),code,root);
            result.append(m.group());
            at=m.end();
        }
        part(result,text.substring(at),code,root);
        return result.toString().replaceAll(" +"," ").trim();
    }

    private static void part(StringBuilder out,String text,String code,File root)throws IOException {
        String s=text.trim();
        if(s.isEmpty())return;
        String ipa;
        switch(code){
            case "zh": case "yue": ipa=Chinese.convert(s,code,root);break;
            case "ja": ipa=Japanese.convert(s,root).replace('β','w');break;
            case "ln": case "kg": case "lua": ipa=Bantu.convert(s,code);break;
            default:
                ipa=raw(s,code.equals("pt-pt")?"pt":code);
                if(ipa==null)throw new IOException("No eSpeak data for "+code);
                ipa=adapt(ipa,code);
        }
        StringBuilder clean=new StringBuilder();
        for(int i=0;i<ipa.length();i++){
            char c=ipa.charAt(i);
            if(Speech.VOCAB.indexOf(c)>0 && c!='_')clean.append(c);
            else if(Character.isLetter(c))throw new IOException("Unsupported sound U+"+Integer.toHexString(c)+" in "+code);
        }
        if(clean.toString().trim().isEmpty()) throw new IOException("No pronunciation for "+code);
        if(out.length()>0 && out.charAt(out.length()-1)!=' ')out.append(' ');
        out.append(clean);
    }

    private static String adapt(String ipa,String code){
        String s=LANGTAG.matcher(ipa).replaceAll("");
        // Use the model's single tokens for tied affricates and diphthongs.
        s=s.replace("a^ɪ","I").replace("a^ʊ","W").replace("e^ɪ","A").replace("o^ʊ","O")
            .replace("ə^ʊ","Q").replace("ɔ^ɪ","Y").replace("d^ʒ","ʤ").replace("d^z","ʣ")
            .replace("t^ʃ","ʧ").replace("t^s","ʦ").replace("s^s","S").replace("^","").replace("-","");
        // Closest v1 tokens for sounds outside this model's inventory.
        if(code.equals("ru"))s=s.replace("y","ɨ").replace("ʲɪ","ʲi").replace("ɭ","l");
        if(code.equals("ko"))s=s.replace("ɐ","a").replace("ɫ","l");
        if(code.equals("ar"))s=s.replace("ʕ","ʔ").replace("ħ","h").replace("q","k");
        return s.replace("ɫ","l").replace("ɭ","l").replace("ɮ","l").replace("ɬ","l")
            .replace("g","ɡ").replace("ɦ","h").replace("ɧ","ʃ").replace("ɝ","ɚ")
            .replace("ʐ","ʒ").replace("ʑ","ʒ")
            .replace("ɱ","m").replace("ʍ","w").replace("ʀ","ʁ").replace("ʙ","b")
            .replace("ɞ","œ").replace("ɘ","ə").replace("ɵ","ø").replace("ɶ","œ")
            .replace("ɢ","ɡ").replace("ʏ","y")
            .replace("ʕ","ʔ").replace("ħ","h")
            .replace("ɺ","ɾ").replace("ʷ","w").replace("ˠ","").replace("ˤ","").replace("ᵐ","m")
            .replace("ʱ","ʰ").replace("ᶿ","θ")
            .replace("ʉ","y").replace("ε","ɛ");
    }
}
