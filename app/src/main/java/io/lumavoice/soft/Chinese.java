// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import java.io.*;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** Mandarin and Cantonese front ends for the Kokoro v1.0 token inventory.
 * The pronunciation data live beside espeak-ng-data, in a directory named han.
 * No network, platform TTS or fallback speaker is used. */
public final class Chinese {
    private Chinese() {}
    private static Lexicon last;

    /** Codes accepted here are zh and yue. The caller handles locale aliases. */
    public static String convert(String text, String code, File root) throws IOException {
        if (!"zh".equals(code) && !"yue".equals(code)) {
            throw new IllegalArgumentException("Expected zh or yue");
        }
        if (text == null || root == null) throw new IllegalArgumentException("Missing text or data root");
        if (text.isEmpty()) return "";
        File file = new File(new File(root,"han"),code+".dat.gz").getAbsoluteFile();
        Lexicon lex;
        synchronized (Chinese.class) {
            if (last == null || !last.file.equals(file)) last = new Lexicon(file,"yue".equals(code));
            lex = last;
        }
        String normalized = expandNumbers(Normalizer.normalize(text,Normalizer.Form.NFKC));
        StringBuilder result = new StringBuilder();
        int from = 0;
        while (from < normalized.length()) {
            int cp = normalized.codePointAt(from);
            int to = from + Character.charCount(cp);
            if (Character.UnicodeScript.of(cp)==Character.UnicodeScript.HAN || cp==0x3007) {
                while (to < normalized.length()) {
                    int next=normalized.codePointAt(to);
                    if (Character.UnicodeScript.of(next)!=Character.UnicodeScript.HAN && next!=0x3007) break;
                    to+=Character.charCount(next);
                }
                lex.append(result,normalized.substring(from,to));
            } else if (isLetter(cp)) {
                // Spell embedded Latin abbreviations. No switch to a different voice.
                addSpace(result);
                result.append(LETTER[Character.toUpperCase(cp)-'A']);
            } else if (Character.isWhitespace(cp)) {
                addSpace(result);
            } else if (cp==0x3002 || cp=='.' || cp==0xff0e) {
                result.append('.');
            } else if (cp==0x3001 || cp==',') {
                result.append(',');
            } else if (cp<=127 && "!?;:".indexOf(cp)>=0) {
                result.append((char)cp);
            } else if (Character.isLetterOrDigit(cp)) {
                throw unsupported(cp);
            } else {
                addSpace(result);
            }
            from=to;
        }
        return result.toString().trim();
    }

    private static boolean isLetter(int cp) {
        return (cp>='A' && cp<='Z') || (cp>='a' && cp<='z');
    }
    private static final String[] LETTER = {
        "ei","biː","siː","diː","iː","ɛf","ʤiː","eiʧ","ai","ʤei",
        "kei","ɛl","ɛm","ɛn","ou","piː","kjuː","ɑɹ","ɛs","tiː","juː",
        "viː","dʌbəljuː","ɛks","wai","zɛd"
    };
    private static IllegalArgumentException unsupported(int cp) {
        return new IllegalArgumentException("No local reading for U+"+Integer.toHexString(cp));
    }
    private static void addSpace(StringBuilder out) {
        if (out.length()>0 && out.charAt(out.length()-1)!=' ') out.append(' ');
    }

    private static final String DIGITS="零一二三四五六七八九";
    private static final String UNITS=" 十百千";
    private static String expandNumbers(String input) {
        StringBuilder out = new StringBuilder();
        for (int i=0;i<input.length();) {
            char c = input.charAt(i);
            if (c<'0' || c>'9') {
                if (c=='.' && i>0 && i+1<input.length() && Character.isDigit(input.charAt(i-1))
                        && Character.isDigit(input.charAt(i+1))) out.append('点');
                else out.append(c);
                ++i;
                continue;
            }
            int end=i+1;
            while (end<input.length() && input.charAt(end)>='0' && input.charAt(end)<='9') ++end;
            boolean digitByDigit = end-i>4 || c=='0' || (end<input.length() && input.charAt(end)=='年')
                    || (i>0 && input.charAt(i-1)=='.');
            boolean zero=false;
            for (int j=i;j<end;++j) {
                int digit=input.charAt(j)-'0', power=end-1-j;
                if (digitByDigit) out.append(DIGITS.charAt(digit));
                else if (digit==0) zero=true;
                else {
                    if (zero) out.append('零');
                    zero=false;
                    if (!(j==i && digit==1 && power==1)) out.append(DIGITS.charAt(digit));
                    if (power>0) out.append(UNITS.charAt(power));
                }
            }
            i=end;
        }
        return out.toString();
    }

    private static final class Lexicon {
        final File file;
        final boolean yue;
        final String[] phones, words;
        final int[] chars;
        final char[] readings;
        final char[][] alternatives;
        final int longest;
        Lexicon(File file,boolean yue) throws IOException {
            this.file=file;
            this.yue=yue;
            int longestWord=0;
            // All strings in this file are nonzero BMP text, UTF-8 encoded.
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                    new GZIPInputStream(new FileInputStream(file),16384),16384))) {
                if (in.readInt()!=0x48414e31 || in.readUnsignedByte()!=(yue?1:0)) throw corrupt();
                phones=new String[1+in.readUnsignedShort()];
                for(int i=1;i<phones.length;i++) phones[i]=in.readUTF();
                chars=new int[in.readUnsignedShort()];
                readings=new char[chars.length];
                int cp=0;
                for (int i=0;i<chars.length;i++) {
                    int gap=in.readUnsignedShort();
                    if(gap==65535) gap+=in.readUnsignedShort();
                    if(gap==0 || (cp+=gap)>0x10ffff) throw corrupt();
                    chars[i]=cp;
                    readings[i]=in.readChar();
                    if(readings[i]==0 || readings[i]>=phones.length) throw corrupt();
                }
                words=new String[in.readUnsignedShort()];
                alternatives=new char[words.length][];
                for(int i=0;i<words.length;i++) {
                    String key=in.readUTF();
                    int count=key.length();
                    if(count<2 || count>10 || (i>0 && key.compareTo(words[i-1])<=0)) throw corrupt();
                    words[i]=key;
                    longestWord=Math.max(longestWord,count);
                    char[] ids=new char[count];
                    for(int j=0;j<count;j++) {
                        char id=in.readChar();
                        if(id>=phones.length) throw corrupt();
                        ids[j]=id;
                    }
                    alternatives[i]=ids;
                }
                if(in.read()!=-1) throw corrupt();
            }
            longest=longestWord;
        }
        private IOException corrupt(){
            return new IOException("Invalid pronunciation table "+file.getName());
        }
        String single(int cp) {
            int i=Arrays.binarySearch(chars,cp);
            if(i<0) throw unsupported(cp);
            return phones[readings[i]];
        }
        void append(StringBuilder out,String text) {
            int count=0;
            // Scalar indices are separate from UTF-16 offsets for Extension B and later.
            int[] cp=new int[text.length()];
            boolean[] word=new boolean[text.length()];
            String[] seq=new String[text.length()];
            int singles=0;
            for(int i=0;i<text.length();) {
                int match=-1;
                for(int n=Math.min(longest,text.length()-i);n>=2;n--) {
                    match=Arrays.binarySearch(words,text.substring(i,i+n));
                    if(match>=0) break;
                }
                if(match<0) {
                    word[count]=(singles%2==0);
                    singles++;
                    int c=text.codePointAt(i);
                    cp[count]=c;
                    seq[count++]=single(c);
                    i+=Character.charCount(c);
                } else {
                    singles=0;
                    word[count]=true;
                    for(char id:alternatives[match]) {
                        int c=text.charAt(i++);
                        cp[count]=c;
                        seq[count++]=(id==0 ? single(c) : phones[id]);
                    }
                }
            }
            if(!yue) sandhi(cp,seq,count);
            for(int i=0;i<count;i++) {
                if(word[i]) addSpace(out);
                out.append(seq[i]);
            }
        }
    }
    /** Local tone adjustments only. Longer sequences depend on segmentation. */
    private static void sandhi(int[] cp,String[] seq,int count) {
        for(int i=0;i+1<count;i++) {
            String next=seq[i+1];
            boolean fourth=next.indexOf('↘')>=0;
            if(cp[i]=='不' && fourth && seq[i].indexOf('↘')>=0) seq[i]=seq[i].replace('↘','↗');
            if(cp[i]=='一' && (i==0 || cp[i-1]!='第') && DIGITS.indexOf(cp[i+1])<0
                    && seq[i].indexOf('→')>=0) {
                if(fourth) seq[i]=seq[i].replace('→','↗');
                else if(next.indexOf('↗')>=0 || next.indexOf('↓')>=0 || next.indexOf('→')>=0)
                    seq[i]=seq[i].replace('→','↘');
            }
            if(seq[i].indexOf('↓')>=0 && next.indexOf('↓')>=0) seq[i]=seq[i].replace('↓','↗');
        }
    }
}
