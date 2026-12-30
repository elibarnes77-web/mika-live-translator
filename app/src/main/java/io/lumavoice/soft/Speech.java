// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;

/** One owner thread runs the engine. Generated PCM is streamed one clause at a time. */
final class Speech implements AutoCloseable {
    static final int RATE = 24000, LIMIT = 155;
    private static final String VOCAB = "_;:,.!?__—…\"()“” ̃ʣʥʦʨᵝꭧAI_____O_Q_ST__W_Yᵊabcdef_hijklmnopqrstuvwxyzɑɐɒæ__βɔɕç_ɖðʤə_ɚɛɜ__ɟ_ɡ______ɥ_ɨɪʝ______ɯɰŋɳɲɴø_ɸθœ__ɹ_ɾɻ_ʁɽʂʃʈʧ_ʊʋ_ʌɣɤ_χʎ___ʒʔ_______ˈˌː___ʰ_ʲ____↓_→↗↘___ᵻ";
    private static final Pattern BREAKS = Pattern.compile("([!?…]+|(?<![0-9])\\.+|\\.+(?![0-9.])|\\n+)(?=\\s|$|[^\\d])");
    private static final Pattern PUNCT = Pattern.compile("(?<!\\d)[,;:.!?…—]+|[,;:.!?…—]+(?!\\d)");
    private static final Pattern CLEAN = Pattern.compile("[^\\p{L}\\p{M}\\p{N}\\s;:,.!?…—'\"()$€£%/&@+\\-=#]");
    private final OrtEnvironment env;
    private final OrtSession session;
    private final FloatBuffer jasmineStyles;
    private static native boolean init(String path);
    private static native String convert(String phrase);
    static native boolean setVoice(String name);
    static native String phonemeTokens(String phrase, int mode);
    private static boolean nativeLoaded;
    /** Load the packaged phonemizer. JNI requires this class name. */
    static synchronized void loadNative() {
        if (nativeLoaded) return;
        System.loadLibrary("luma");
        System.loadLibrary("mikaphoneme");
        nativeLoaded = true;
    }
    interface Sink {
        boolean active();
        boolean write(byte[] samples);
    }
    private static FloatBuffer table(File dir,String name) throws IOException {
        byte[] voice=Files.readAllBytes(new File(dir,name).toPath());
        if(voice.length!=510*256*4)throw new IOException("Unexpected style table.");
        return ByteBuffer.wrap(voice).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    }
    Speech(File dir) throws Exception {
        if (!init(dir.getAbsolutePath())) throw new IOException("Pronunciation data could not be loaded.");
        JapaneseReadings.load(new File(dir,"kanji_readings.tsv"));
        MandarinPhonemes.load(new File(dir,"mandarin_phonemes.tsv"));
        jasmineStyles=table(dir,"jasmine.bin");
        env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions opts = new OrtSession.SessionOptions()){
            // v1.1.4: 2 threads measured fastest on the S23 (4 threads was slower). Same output bytes.
            opts.setIntraOpNumThreads(Math.max(1,Math.min(2,Runtime.getRuntime().availableProcessors())));
            opts.setInterOpNumThreads(1);
            opts.setMemoryPatternOptimization(false);
            opts.setCPUArenaAllocator(true);
            opts.addConfigEntry("session.intra_op.allow_spinning","0");
            session=env.createSession(new File(dir,"kokoro-v1.0.int8.onnx").getAbsolutePath(),opts);
        }
    }
    static String normalize(String input) {
        return CLEAN.matcher(input.replace('’','\'').replace('‘','\'').replace("–","—")
                .replace("“","").replace("”","").replace("\"","")
                .replaceAll("(?i)\\bEli\\b","Ee lye")
                .replaceAll("(?i)\\bMika\\b","Meeka")
                .replaceAll("(?i)\\bRealmForge\\b","Realm Forge")
                .replaceAll("(?i)\\bLuma\\b","Looma")
                .replaceAll("(?i)\\b(Mr|Mrs|Ms|Dr|Prof|St)\\.(?=\\s+\\p{Lu})","$1"))
                .replaceAll(" ").replaceAll("[\\t\\r ]+"," ").trim();
    }
    private void appendPhrase(StringBuilder out,String raw,String language) throws IOException {
        String s=raw.trim();
        if (s.isEmpty()) return;
        if (raw.startsWith(" ") && out.length()>0) out.append(' ');
        String ipa=PhonemeNormalizer.normalize(phonemize(s, language));
        if (ipa==null) throw new IOException("Unable to read the text.");
        out.append(ipa);
    }
    String phonemes(String s, String language) throws IOException {
        StringBuilder out=new StringBuilder();
        Matcher m=PUNCT.matcher(s);
        int pos=0;
        while(m.find()){
            appendPhrase(out,s.substring(pos,m.start()), language);
            out.append(m.group()); pos=m.end();
        }
        appendPhrase(out,s.substring(pos), language);
        return out.toString().replaceAll(" +"," ").trim();
    }
    private String phonemize(String text, String language) throws IOException {
        String code=VoiceLanguages.normalize(language);
        String voice=VoiceLanguages.espeakVoice(code);
        if (voice==null) throw new IOException("No pronunciation voice for "+code+".");
        if (!setVoice(voice)) throw new IOException("Could not switch pronunciation to "+voice+".");
        if ("en".equals(code)) {
            String ipa=convert(text);
            if (ipa==null) throw new IOException("Unable to read the text.");
            return ipa;
        }
        if ("ja".equals(code)) text=JapaneseReadings.toHiragana(text);
        if ("zh".equals(code)) {
            String tokens=phonemeTokens(text, 0);
            if (tokens==null) throw new IOException("Unable to read the text.");
            return MandarinPhonemes.fromMnemonics(tokens);
        }
        String ipa=convert(text);
        if (ipa==null) throw new IOException("Unable to read the text.");
        if ("yue".equals(code)) return ipa.replaceAll("[0-9]", "");
        return ipa;
    }
    private float[] generate(String ipa,float speed,FloatBuffer styles) throws Exception {
        int n=ipa.length();
        long[][] ids=new long[1][n+2];
        for(int i=0;i<n;i++) ids[0][i+1]=VOCAB.indexOf(ipa.charAt(i));
        float[][] style=new float[1][256];
        styles.position(n*256); styles.get(style[0]);
        try(OnnxTensor tokens=OnnxTensor.createTensor(env,ids);
            OnnxTensor voice=OnnxTensor.createTensor(env,style);
            OnnxTensor tempo=OnnxTensor.createTensor(env,new float[]{speed})){
            Map<String,OnnxTensor> args = new HashMap<>();
            args.put("tokens",tokens); args.put("style",voice); args.put("speed",tempo);
            try(OrtSession.Result result=session.run(args)){
                return (float[])result.get(0).getValue();
            }
        }
    }
    // Waveform-similarity overlap-add. Use only when Jasmine's neural duration is
    // short for the intended cadence. Samples are copied at unit pitch.
    private static double similarity(float[] output,int at,float[] in,int offset,int overlap,int step){
        double ab=0,aa=1e-10,bb=1e-10;
        for(int i=0;i<overlap;i+=step){
            float a=output[at+i],b=in[offset+i];
            ab+=a*b;aa+=a*a;bb+=b*b;
        }
        return ab/Math.sqrt(aa*bb);
    }
    static float[] lengthen(float[] in,int desired){
        final int hop=576,overlap=360,frame=hop+overlap,seek=192;
        int target=Math.min(desired,(int)(in.length*1.28));
        if(in.length<frame*4||target<=in.length+72)return in;
        float[] out=new float[target];
        System.arraycopy(in,0,out,0,frame);
        for(int at=hop;at+overlap<target;at+=hop){
            int width=Math.min(frame,target-at);
            int center=(int)Math.round(at*(in.length-(double)frame)/(target-frame));
            center=Math.max(0,Math.min(in.length-width,center));
            int lo=Math.max(0,center-seek),hi=Math.min(in.length-width,center+seek);
            int best=center;
            if(width==frame){
                double score=-2;
                for(int off=lo;off<=hi;off+=3){
                    double match=similarity(out,at,in,off,overlap,3)-.00018*Math.abs(off-center);
                    if(match>score){score=match;best=off;}
                }
                int anchor=best;score=-2;
                for(int off=Math.max(lo,anchor-3);off<=Math.min(hi,anchor+3);off++){
                    double match=similarity(out,at,in,off,overlap,1)-.00018*Math.abs(off-center);
                    if(match>score){score=match;best=off;}
                }
            }else best=in.length-width;
            for(int i=0;i<overlap;i++){
                float x=(i+1f)/(overlap+1f);
                x=x*x*(3-2*x);
                out[at+i]+=x*(in[best+i]-out[at+i]);
            }
            System.arraycopy(in,best+overlap,out,at+overlap,width-overlap);
            if(width<frame)break;
        }
        return out;
    }
    static byte[] samples(float[] wave,double ratio,int desired) {
        int start=0, end=wave.length;
        while(start<end && Math.abs(wave[start])<=.005) start++;
        while(end>start && Math.abs(wave[end-1])<=.005) end--;
        if(start==end) return new byte[0];
        start=Math.max(0,start-1560); end=Math.min(wave.length,end+2639);
        int count=Math.max(0,(int)Math.ceil((end-start-1)/ratio));
        float[] values=new float[count];
        double peak=.0001;
        for(int i=0;i<count;i++){
            double t=Math.min(end-1,start+i*ratio);
            int j=(int)t;
            double a=wave[j]+(t-j)*(wave[Math.min(j+1,end-1)]-wave[j]);
            double fade=Math.min(1.0,Math.min(i,count-1-i)/239.0);
            values[i]=(float)(a*fade);
            peak=Math.max(peak,Math.abs(values[i]));
        }
        values=lengthen(values,desired);
        count=values.length;
        byte[] buf=new byte[count*2];
        double gain=Math.min(.98,.965/peak);
        for(int i=0;i<count;i++){
            int value=(int)Math.round(values[i]*gain*32767);
            buf[2*i]=(byte)value;
            buf[2*i+1]=(byte)(value>>8);
        }
        return buf;
    }
    // v1.1.4: the first chunk of a reading is kept short so sound starts sooner.
    // Later chunks keep the normal size. Cuts at a clause mark when there is one.
    static final int FIRST_LIMIT = 45;
    private static boolean firstChunkPending = true;
    static void resetFirstChunk(){ firstChunkPending = true; }
    private static void splitFirstChunk(List<String> render){
        if(!firstChunkPending || render.isEmpty()) return;
        firstChunkPending = false;
        String first = render.get(0);
        if(first.length() <= FIRST_LIMIT + 10) return;
        int cut = -1;
        for(int i=Math.min(first.length()-1, FIRST_LIMIT + 15); i>=FIRST_LIMIT/2; i--){
            char c = first.charAt(i);
            if(c==',' || c==';' || c==':' || c=='—'){ cut = i+1; break; }
        }
        if(cut < 0){
            int i = first.lastIndexOf(' ', FIRST_LIMIT);
            if(i >= FIRST_LIMIT/2) cut = i;
        }
        if(cut <= 0 || cut >= first.length()) return;
        String a = first.substring(0,cut).trim(), b = first.substring(cut).trim();
        if(a.isEmpty() || b.isEmpty()) return;
        render.set(0,a);
        render.add(1,b);
    }
    private static void split(List<String> parts,String s,int limit) {
        while(s.length()>limit){
            int i=s.lastIndexOf(' ',limit);
            if(i<limit/3) i=limit;
            parts.add(s.substring(0,i).trim());
            s=s.substring(i).trim();
        }
        if(!s.isEmpty()) parts.add(s);
    }
    // Split at sentence boundaries first. Long clauses are cut at spaces before the model limit.
    static List<String> sentences(String text) {
        String s=normalize(text);
        ArrayList<String> result=new ArrayList<>();
        Matcher m=BREAKS.matcher(s);
        int p=0;
        while(m.find()){
            String x=s.substring(p,m.end()).trim();
            if(!x.isEmpty()) result.add(x);
            p=m.end();
        }
        if(p<s.length()) result.add(s.substring(p).trim());
        return result;
    }
    static int pauseMs(boolean jasmine){return jasmine?800:470;}
    static int pauseBytes(boolean jasmine,float rate){return 2*(int)(pauseMs(jasmine)*24/Math.max(.85f,Math.min(rate,1.4f)));}
    void speak(String text,float rate,float pitch,Sink sink)throws Exception{
        speak(text,"en",rate,pitch,sink);
    }
    void speak(String text,String language,float rate,float pitch,Sink sink)throws Exception{
        boolean jasmine=true;
        double multiplier=Math.max(.76,Math.min(1.28,pitch));
        float speed=(float)Math.max(.49,Math.min(1.55,(jasmine?.66:.83)*rate/multiplier));
        double ratio=(jasmine?1.0:.985)*multiplier;
        boolean spoken=false;
        int gap=0;
        for(String sentence : sentences(text)){
            List<String> blocks=new ArrayList<>();
            split(blocks,sentence,210);
            for(String block:blocks){
                if(!sink.active()) return;
                List<String> render=new ArrayList<>();
                String phones=phonemes(block, language);
                split(render,phones,LIMIT);
                splitFirstChunk(render);
                String plain=block.replace("Ee lye","Eli").replace("Realm Forge","RealmForge");
                int words=plain.trim().split("\\s+").length;
                double seconds=(words/1.6-.8)/Math.max(.75f,Math.min(rate,1.5f));
                for (String ipa:render){
                    if(!sink.active()) return;
                    if(!ipa.matches(".*[\\p{L}].*")) continue;
                    if(gap>0 && spoken && !sink.write(new byte[2*(int)(gap*24/Math.max(.85f,Math.min(rate,1.4f)))])) return;
                    gap=0;
                    int desired=jasmine?(int)Math.round(seconds*RATE*ipa.length()/Math.max(1,phones.length())):0;
                    byte[] audio=samples(generate(ipa,speed,jasmineStyles),ratio,desired);
                    if(!sink.active()) return;
                    if(audio.length>0) {
                        spoken=true;
                        if(!sink.write(audio)) return;
                        gap=60;
                    }
                }
            }
            gap=pauseMs(jasmine);
        }
        if(!spoken && sink.active()) sink.write(new byte[2400]);
    }
    public void close()throws OrtException {session.close();}
}
