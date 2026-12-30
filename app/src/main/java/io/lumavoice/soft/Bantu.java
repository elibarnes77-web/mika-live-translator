// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import java.text.Normalizer;
import java.util.Locale;

/** Experimental grapheme rules, not tone prediction. Only written accents can
 * be used. Unknown scripts and unwritten numbers are rejected explicitly. */
final class Bantu {
    private Bantu() {}
    static String convert(String value,String language){
        boolean luba=language.equals("lua"), lingala=language.equals("ln");
        String s=Normalizer.normalize(value.toLowerCase(Locale.ROOT),Normalizer.Form.NFD);
        StringBuilder out=new StringBuilder();
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(Character.isWhitespace(c)||c=='-'||c=='\''){out.append(' ');continue;}
            if(c=='\u0301'||c=='\u0302'||c=='\u030c'){
                int p=out.length()-1;
                if(p>=0 && "aeiouɛɔ".indexOf(out.charAt(p))>=0)out.insert(p,'ˈ');
                continue;
            }
            if(Character.getType(c)==Character.NON_SPACING_MARK)continue;
            if(s.startsWith("tsh",i)||s.startsWith("tch",i)){out.append("ʧ");i+=2;continue;}
            if(s.startsWith("dzh",i)){out.append("ʤ");i+=2;continue;}
            if(s.startsWith("ngb",i)){out.append("ŋɡb");i+=2;continue;}
            if(s.startsWith("ny",i)){out.append("ɲ");i++;continue;}
            if(s.startsWith("ng",i)){out.append("ŋɡ");i++;continue;}
            if(s.startsWith("sh",i)){out.append("ʃ");i++;continue;}
            if(s.startsWith("ch",i)){out.append(luba?"ʧ":"ʃ");i++;continue;}
            if(s.startsWith("ts",i)){out.append("ʦ");i++;continue;}
            if(s.startsWith("dz",i)){out.append("ʣ");i++;continue;}
            if(s.startsWith("dj",i)){out.append("ʤ");i++;continue;}
            if(s.startsWith("zh",i)){out.append("ʒ");i++;continue;}
            if(s.startsWith("kh",i)){out.append("x");i++;continue;}
            if(s.startsWith("ph",i)){out.append("pʰ");i++;continue;}
            if(s.startsWith("th",i)){out.append("tʰ");i++;continue;}
            if("aeiouɛɔ".indexOf(c)>=0 && i+1<s.length() && s.charAt(i+1)==c){out.append(c).append('ː');i++;continue;}
            if(!lingala && i+1<s.length() && "aeoɛɔ".indexOf(s.charAt(i+1))>=0){
                if(c=='i'){out.append('j');continue;}
                if(c=='u'){out.append('w');continue;}
            }
            switch(c){
                case 'y':out.append('j');break;
                case 'g':out.append('ɡ');break;
                case 'j':out.append(luba?"ʤ":"ʒ");break;
                case 'c':out.append(luba?"ʧ":"k");break;
                case 'r':out.append('ɾ');break;
                case 'q':out.append('k');break;
                case 'x':out.append("ks");break;
                default:
                    if("abdefhiklmnopstuvwzɛɔŋɲ".indexOf(c)<0)
                        throw new IllegalArgumentException("Write "+language+" as words using the Latin alphabet");
                    out.append(c);
            }
        }
        return out.toString();
    }
}
