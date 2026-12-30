// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/** Offline Japanese reading and Kokoro v1 phoneme conversion. No Android service required. */
final class Japanese {
    private Japanese() {}
    private static Lexicon cached;
    private static File cachedFile;
    private static synchronized Lexicon dictionary(File root) throws IOException {
        File file = new File(root, "jp/lex.gz");
        if (cached == null || !file.equals(cachedFile)) {
            cached = new Lexicon(file);
            cachedFile = file;
        }
        return cached;
    }

    private static final class Word {
        final Word previous;
        final int context, cost;
        final String pronunciation;
        Word(Word prev, int id, int score, String kana) {
            previous = prev; context = id; cost = score; pronunciation = kana;
        }
    }

    /** Sorted flat records avoid constructing hundreds of thousands of Java strings. */
    private static final class Lexicon {
        final int contexts, longest;
        final byte[] transition, entries;
        final int[] offsets;

        Lexicon(File file) throws IOException {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                    new GZIPInputStream(new FileInputStream(file), 32768), 32768))) {
                if (in.readInt() != 0x4a503032) throw new IOException("Wrong Japanese lexicon format");
                contexts = in.readUnsignedShort();
                longest = in.readUnsignedByte();
                int size = in.readInt(), n = in.readInt();
                if (contexts != 1316 || size < 1 || size > 410000 || n < 1 || n > 10000000 || longest < 1)
                    throw new IOException("Bad Japanese dictionary dimensions");
                transition = new byte[contexts*contexts];
                entries = new byte[n];
                offsets = new int[size];
                in.readFully(transition);
                // The two columns of lengths are separate from the suffix bytes.
                // Each record shares its prefix with the previous record.
                int[] lengths = new int[size];
                readLengths(in, lengths);
                readLengths(in, offsets);
                int p=0;
                for (int i=0; i<size; i++) {
                    int key=lengths[i], kana=offsets[i];
                    int kLength=(key>>>8)+(key&255), rLength=(kana>>>8)+(kana&255);
                    int next=p+5+2*kLength+rLength;
                    if (next>n || kLength>longest) throw new IOException("Bad Japanese lexicon dimensions");
                    offsets[i]=p;
                    entries[p]=(byte)kLength;
                    entries[p+1]=(byte)rLength;
                    int context=in.readUnsignedShort();
                    if (context>=contexts) throw new IOException("Bad Japanese context");
                    entries[p+2]=(byte)(context>>>8);
                    entries[p+3]=(byte)context;
                    lengths[i]=(key&0xff00)|(kana>>>8);
                    p=next;
                }
                if (p!=n) throw new IOException("Invalid Japanese dictionary length");
                for (int off:offsets) entries[off+4]=in.readByte();
                for (int channel=0; channel<2; channel++) {
                    int last=0;
                    for (int i=0; i<size; i++) {
                        int off=offsets[i];
                        int dst=off+5+(channel==0 ? 0 : 2*u8(off));
                        int shared=channel==0 ? (lengths[i]>>>8)*2 : lengths[i]&255;
                        int total=channel==0 ? 2*u8(off) : u8(off+1);
                        if (shared>0) System.arraycopy(entries,last,entries,dst,shared);
                        in.readFully(entries,dst+shared,total-shared);
                        if (channel==1) {
                            for (int j=0; j<total; j++) {
                                int v=u8(dst+j);
                                if (v==0 || (v>90 && v!=92)) throw new IOException("Bad Japanese reading");
                            }
                        }
                        last=dst;
                    }
                }
                if(in.read()!=-1) throw new IOException("Trailing Japanese data");
            }
        }
        static void readLengths(DataInputStream in, int[] lengths) throws IOException {
            int prev=0;
            for(int i=0; i<lengths.length; i++) {
                int token=in.readUnsignedByte();
                int shared=token==255 ? in.readUnsignedByte() : token>>>4;
                int extra=token==255 ? in.readUnsignedByte() : token&15;
                if(shared>prev || shared+extra==0 || shared+extra>255)
                    throw new IOException("Invalid Japanese prefix");
                lengths[i]=(shared<<8)|extra;
                prev=shared+extra;
            }
        }
        int u8(int p) { return entries[p] & 255; }
        int u16(int p) { return (u8(p)<<8)|u8(p+1); }

        int compare(int record, String text, int start, int count) {
            int size = u8(record);
            for (int i = 0; i < size && i < count; i++) {
                int delta = u16(record+5+2*i) - text.charAt(start+i);
                if (delta != 0) return delta;
            }
            return size-count;
        }
        boolean hasPrefix(int p,String text,int start,int size) {
            if (u8(p)<=size) return false;
            for (int i=0; i<size; i++)
                if (u16(p+5+2*i)!=text.charAt(start+i)) return false;
            return true;
        }
        String reading(int p) {
            int base = p+5+2*u8(p);
            char[] chars = new char[u8(p+1)];
            for (int i=0; i<chars.length; i++) chars[i] = (char)(0x30a0+u8(base+i));
            return new String(chars);
        }
        Word link(ArrayDeque<Word> from, int id, int score, String pron) {
            Word best = null;
            int cost = Integer.MAX_VALUE;
            for (Word prev : from) {
                int total = prev.cost + transition[prev.context*contexts+id] + score;
                if (total < cost) { cost = total; best = prev; }
            }
            return new Word(best,id,cost,pron);
        }
        // Keep just the cheapest path for each right context at each word boundary.
        void offer(ArrayDeque<Word> dst, Word w) {
            for (Word old : dst) {
                if (old.context == w.context) {
                    if (old.cost <= w.cost) return;
                    dst.remove(old); break;
                }
            }
            dst.addLast(w);
        }
        void append(String text, StringBuilder out) throws IOException {
            int len = text.length();
            if (len == 0) return;
            @SuppressWarnings("unchecked")
            ArrayDeque<Word>[] lattice = (ArrayDeque<Word>[]) new ArrayDeque<?>[len+1];
            for (int i=0; i<=len; i++) lattice[i]=new ArrayDeque<>();
            lattice[0].add(new Word(null,0,0,""));
            for (int start = 0; start < len; start++) {
                if (lattice[start].isEmpty()) continue;
                for (int size=1; size<=longest && start+size<=len; size++) {
                    int lo=0, hi=offsets.length;
                    while (lo<hi) {
                        int mid=(lo+hi)>>>1;
                        if (compare(offsets[mid],text,start,size)<0) lo=mid+1;
                        else hi=mid;
                    }
                    for (int j=lo; j<offsets.length && compare(offsets[j],text,start,size)==0; j++) {
                        int p=offsets[j];
                        offer(lattice[start+size],link(lattice[start],u16(p+2),entries[p+4],reading(p)));
                    }
                    if (lo==offsets.length) break;
                    int q=lo;
                    while (q<offsets.length && u8(offsets[q])==size &&
                           compare(offsets[q],text,start,size)==0) q++;
                    if (q==offsets.length || !hasPrefix(offsets[q],text,start,size)) break;
                }
                char c = text.charAt(start);
                if (kana(c)) {
                    offer(lattice[start+1],link(lattice[start],1285,103,kata(c)+""));
                    if (c >= 'ァ' && (start==0 || text.charAt(start-1) < 'ァ' ||
                                      text.charAt(start-1) > 'ヺ')) {
                        int j=start+1;
                        while (j<len && ((text.charAt(j)>='ァ' && text.charAt(j)<='ヺ') ||
                                         text.charAt(j)=='ー')) j++;
                        if (j>start+1) offer(lattice[j],link(lattice[start],1285,75,text.substring(start,j)));
                    }
                }
            }
            if (lattice[len].isEmpty())
                throw new IOException("No Japanese reading available. Supply kana for unfamiliar kanji or names.");
            Word best = link(lattice[len],0,0,"").previous;
            ArrayDeque<String> tokens = new ArrayDeque<>();
            while (best.previous != null) {
                tokens.addFirst(best.pronunciation); best = best.previous;
            }
            StringBuilder joined = new StringBuilder();
            for (String token:tokens) {
                if (joined.length()>0 && "ァィゥェォャュョヮー".indexOf(token.charAt(0))<0 &&
                    joined.charAt(joined.length()-1)!='ッ') joined.append(' ');
                joined.append(token);
            }
            add(out,phones(joined.toString()));
        }
    }

    private static boolean kana(char c) {
        return (c>='ぁ' && c<='ゖ') || (c>='ァ' && c<='ヺ') || c=='ー';
    }
    private static char kata(char c) {
        return c>='ぁ' && c<='ゖ' ? (char)(c+0x60) : c;
    }
    private static final String[] MORA = (
        "a a i i ɯ ɯ e e o o ka ɡa kʲi ɡʲi kɯ ɡɯ ke ɡe ko ɡo "+
        "sa ʣa ɕi ʥi sɨ zɨ se ʣe so ʣo ta da ʨi ʥi ʔ ʦɨ zɨ te de to do "+
        "na ɲi nɯ ne no ha ba pa çi bʲi pʲi ɸɯ bɯ pɯ he be pe ho bo po "+
        "ma mʲi mɯ me mo ja ja jɯ jɯ jo jo ɾa ɾʲi ɾɯ ɾe ɾo βa βa i e o ɴ "+
        "vɯ ka ke va vʲi ve vo").split(" ");
    private static String phones(String source) {
        StringBuilder result = new StringBuilder();
        for (int i=0; i<source.length(); i++) {
            char c=source.charAt(i);
            if (c==' ') { result.append(' '); continue; }
            if (c=='ー') { result.append('ː'); continue; }
            char next = i+1<source.length() ? source.charAt(i+1) : 0;
            String phone=MORA[c-'ァ'];
            if (c=='ン' && next>='ァ' && next<='ヺ') {
                char following=MORA[next-'ァ'].charAt(0);
                if ("mpb".indexOf(following)>=0) phone="m";
                else if ("kɡ".indexOf(following)>=0) phone="ŋ";
                else if ("ɲʨʥ".indexOf(following)>=0) phone="ɲ";
                else if ("ntdɾzʣ".indexOf(following)>=0) phone="n";
            } else if ("ァィゥェォャュョヮ".indexOf(next)>=0 && c!='ッ' && c!='ン') {
                String onset=phone.substring(0,phone.length()-1);
                if (c=='イ') onset="j";
                else if (c=='ウ') onset="β";
                else if (c=='テ' || c=='デ') onset+="ʲ";
                else if (c=='ク' || c=='グ') onset+="ᵝ";
                else if (c=='ツ' && next=='ィ') onset="ʦʲ";
                else if (c=='フ' && (next=='ィ' || next=='ュ')) onset="ɸʲ";
                else if (c=='ヴ' && next=='ィ') onset="vʲ";
                String vowel=MORA[next-'ァ'];
                phone=onset+(next=='ュ' && !onset.equals("j")?"ɨ":vowel.substring(vowel.length()-1));
                i++;
            }
            result.append(phone);
        }
        return result.toString();
    }

    private static final String[] LETTER = ("エー ビー シー ディー イー エフ ジー エイチ アイ ジェー ケー エル エム "+
        "エヌ オー ピー キュー アール エス ティー ユー ブイ ダブリュー エックス ワイ ゼット").split(" ");
    private static final String[] DIGIT = "ゼロ イチ ニ サン ヨン ゴ ロク ナナ ハチ キュー".split(" ");
    private static String number(String s) {
        StringBuilder out = new StringBuilder();
        if (s.length()>12 || s.charAt(0)=='0') {
            for (int i=0;i<s.length();i++) out.append(DIGIT[s.charAt(i)-'0']);
            return out.toString();
        }
        String[] big={"","マン","オク"}, small={"","ジュー","ヒャク","セン"};
        boolean any=false;
        for (int i=0;i<s.length();i++) {
            int power=s.length()-1-i, n=s.charAt(i)-'0', p=power%4;
            if (n>0) {
                any=true;
                if (p==2 && n==3) out.append("サンビャク");
                else if (p==2 && n==6) out.append("ロッピャク");
                else if (p==2 && n==8) out.append("ハッピャク");
                else if (p==3 && n==3) out.append("サンゼン");
                else if (p==3 && n==8) out.append("ハッセン");
                else {
                    if (n!=1 || p==0) out.append(DIGIT[n]);
                    out.append(small[p]);
                }
            }
            if (p==0) {
                if (any) out.append(big[power/4]);
                any=false;
            }
        }
        return out.toString();
    }
    private static void add(StringBuilder out, String p) {
        if (p.isEmpty()) return;
        if (out.length()>0) out.append(' ');
        out.append(p);
    }
    static String convert(String text, File root) throws IOException {
        String s = Normalizer.normalize(text, Normalizer.Form.NFKC);
        if (s.length()>4096) throw new IOException("Split long Japanese phrases first.");
        Lexicon lex = dictionary(root);
        StringBuilder out=new StringBuilder();
        int start=0;
        for (int i=0;i<s.length();i++) {
            char c=s.charAt(i);
            if (kana(c) || c=='々' || Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN) continue;
            lex.append(s.substring(start,i),out);
            if (c>='0' && c<='9') {
                int j=i+1;
                while (j<s.length() && s.charAt(j)>='0' && s.charAt(j)<='9') j++;
                add(out,phones(number(s.substring(i,j))));
                i=j-1;
            } else if ((c>='a' && c<='z') || (c>='A' && c<='Z')) {
                add(out,phones(LETTER[Character.toUpperCase(c)-'A']));
            } else if ("、。,.?!:;…".indexOf(c)>=0) {
                out.append(c=='、'?',':c=='。'?'.':c);
            } else if (Character.isLetterOrDigit(c) || Character.isSurrogate(c)) {
                throw new IOException("Unhandled Japanese character U+"+Integer.toHexString(c).toUpperCase(Locale.ROOT));
            }
            start=i+1;
        }
        lex.append(s.substring(start),out);
        return out.toString();
    }
}
