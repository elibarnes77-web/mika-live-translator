// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;

/** One owner thread runs the engine. Generated PCM is streamed one clause at a time. */
public final class Speech implements AutoCloseable {
    public static final int RATE = 24000;
    private static final int LIMIT = 155;
    static final String VOCAB = "_;:,.!?__—…\"()“” ̃ʣʥʦʨᵝꭧAI_____O_Q_ST__W_Yᵊabcdef_hijklmnopqrstuvwxyzɑɐɒæ__βɔɕç_ɖðʤə_ɚɛɜ__ɟ_ɡ______ɥ_ɨɪʝ______ɯɰŋɳɲɴø_ɸθœ__ɹ_ɾɻ_ʁɽʂʃʈʧ_ʊʋ_ʌɣɤ_χʎ___ʒʔ_______ˈˌː___ʰ_ʲ____↓_→↗↘___ᵻ";
    private static final Pattern BREAKS = Pattern.compile("([!?…]+|(?<![0-9])\\.+|\\.+(?![0-9.])|\\n+)(?=\\s|$|[^\\d])");
    private static final Pattern PUNCT = Pattern.compile("(?<!\\d)[,;:.!?…—]+|[,;:.!?…—]+(?!\\d)");
    private static final Pattern CLEAN = Pattern.compile("[^\\p{L}\\p{M}\\p{N}\\s;:,.!?…—'\"()$€£%/&@+\\-=#]");
    private final OrtEnvironment env;
    private final OrtSession session;
    private final FloatBuffer jasmineStyles;
    private final Map<String,Voice> voices=new LinkedHashMap<>();
    private static final class Voice {
        final String engine; final FloatBuffer styles; final float speed; final double ratio;
        final int clauseMs; final int sentenceMs; final boolean lengthen;
        Voice(String engine,FloatBuffer styles,float speed,double ratio,int clauseMs,int sentenceMs,boolean lengthen){
            this.engine=engine; this.styles=styles; this.speed=speed; this.ratio=ratio;
            this.clauseMs=clauseMs; this.sentenceMs=sentenceMs; this.lengthen=lengthen;
        }
    }

    public static native boolean init(String path);
    public static native String convert(String phrase);
    public static native String convertLang(String phrase,String langCode) throws IOException;
    public static String convert(String phrase,String langCode) throws IOException {
        return convertLang(phrase,langCode);
    }
    static { System.loadLibrary("luma"); }
    public interface Sink {
        boolean active();
        boolean write(byte[] samples);
    }
    private static FloatBuffer table(File dir,String name) throws IOException {
        byte[] voice=Files.readAllBytes(new File(dir,name).toPath());
        if(voice.length!=510*256*4)throw new IOException("Unexpected style table.");
        return ByteBuffer.wrap(voice).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    }
    public Speech(File dir) throws Exception {
        this(dir,new File(dir,"kokoro-v1.0.int8.onnx"));
    }
    public Speech(File dir, File model) throws Exception {
        if(!model.isFile() || model.length()!=92361271L)throw new IOException("Expected Kokoro v1.0 int8 model");
        if (!init(dir.getAbsolutePath())) throw new IOException("English pronunciation data could not be loaded.");
        jasmineStyles=table(dir,"jasmine.bin");
        loadVoices(dir);
        env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions opts = new OrtSession.SessionOptions()){
            opts.setIntraOpNumThreads(Math.max(1,Math.min(4,Runtime.getRuntime().availableProcessors())));
            opts.setInterOpNumThreads(1);
            opts.setMemoryPatternOptimization(false);
            opts.setCPUArenaAllocator(true);
            opts.addConfigEntry("session.intra_op.allow_spinning","0");
            session=env.createSession(model.getAbsolutePath(),opts);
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
    private static void appendPhrase(StringBuilder out,String raw) throws IOException {
        String s=raw.trim();
        if (s.isEmpty()) return;
        if (raw.startsWith(" ") && out.length()>0) out.append(' ');
        String ipa=convert(s);
        if (ipa==null) throw new IOException("Unable to read the text.");
        for(int i=0;i<ipa.length();i++) {
            char ch=ipa.charAt(i);
            if (VOCAB.indexOf(ch)>0) out.append(ch);
        }
    }
    static String phonemes(String s) throws IOException {
        StringBuilder out=new StringBuilder();
        Matcher m=PUNCT.matcher(s);
        int pos=0;
        while(m.find()){
            appendPhrase(out,s.substring(pos,m.start()));
            out.append(m.group()); pos=m.end();
        }
        appendPhrase(out,s.substring(pos));
        return out.toString().replaceAll(" +"," ").trim();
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
    private static void split(List<String> parts,String s,int limit) {
        while(s.length()>limit){
            int i=s.lastIndexOf(' ',limit);
            if(i<limit/3) i=limit;
            if(Character.isHighSurrogate(s.charAt(i-1)))i--;
            parts.add(s.substring(0,i).trim());
            s=s.substring(i).trim();
        }
        if(!s.isEmpty()) parts.add(s);
    }
    // Split at sentence boundaries first. Long clauses are cut at spaces before the model limit.
    static List<String> sentences(String text,boolean english) {
        String s=english?normalize(text):LanguagePhones.clean(text);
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
    /** Jasmine only. 0.66 tempo, neutral pitch, 800 ms between sentences and
     * at the end. Deliver on a worker thread to a 24 kHz mono PCM16 sink. */
    public synchronized void speak(String text,String langCode,Sink sink)throws Exception{
        speakJasmine(text,langCode,sink);
    }

    /** Voice ids come from voices.txt. Jasmine keeps the original path. */
    public synchronized void speak(String text,String langCode,String voice,Sink sink)throws Exception{
        if(voice==null || voice.equals("jasmine")){
            speakJasmine(text,langCode,sink);
            return;
        }
        Voice chosen=voices.get(voice);
        if(chosen==null)throw new IOException("Unknown voice");
        if("jasmine".equals(chosen.engine)){
            speakJasmine(text,langCode,sink);
            return;
        }
        speakStyled(text,langCode,sink,chosen.styles,chosen.speed,chosen.ratio,chosen.clauseMs,chosen.sentenceMs,chosen.lengthen);
    }

    private void loadVoices(File dir)throws IOException {
        File list=new File(dir,"voices.txt");
        if(!list.isFile())throw new IOException("Missing voices.txt");
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(new FileInputStream(list),"UTF-8"))){
            String line;
            while((line=reader.readLine())!=null){
                line=line.trim();
                if(line.isEmpty() || line.startsWith("#"))continue;
                String[] parts=line.split("\\|",-1);
                if(parts.length!=10)throw new IOException("Bad voice line");
                String id=parts[0];
                voices.put(id,new Voice(parts[2],table(dir,parts[1]),Float.parseFloat(parts[3]),Double.parseDouble(parts[4]),
                    Integer.parseInt(parts[5]),Integer.parseInt(parts[6]),Boolean.parseBoolean(parts[7])));
            }
        }
        if(!voices.containsKey("jasmine"))throw new IOException("Jasmine voice is missing");
    }

    /** Imported voices live outside the bundled asset directory and survive app updates. */
    public synchronized void loadImported(File dir)throws IOException {
        voices.keySet().removeIf(id -> id.startsWith("import-"));
        if(dir==null || !dir.isDirectory())return;
        File list=new File(dir,"voices.txt");
        if(!list.isFile())return;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(new FileInputStream(list),"UTF-8"))){
            String line;
            while((line=reader.readLine())!=null){
                line=line.trim();
                if(line.isEmpty() || line.startsWith("#"))continue;
                String[] parts=line.split("\\|",-1);
                if(parts.length!=10 || !parts[0].startsWith("import-"))throw new IOException("Bad imported voice line");
                voices.put(parts[0],new Voice(parts[2],table(dir,parts[1]),Float.parseFloat(parts[3]),Double.parseDouble(parts[4]),
                    Integer.parseInt(parts[5]),Integer.parseInt(parts[6]),Boolean.parseBoolean(parts[7])));
            }
        }
    }

    /** Preview a style table with the imported voice timing. */
    public synchronized void speakImported(String text,String langCode,File tableFile,float speed,double pitch,int pauseMs,Sink sink)throws Exception{
        speakStyled(text,langCode,sink,table(tableFile.getParentFile(),tableFile.getName()),speed,pitch,60,pauseMs,false);
    }

    /** Host preview for a style table that is not one of the four shipped voices. */
    public synchronized void speakTable(String text,String langCode,FloatBuffer styles,Sink sink)throws Exception{
        speakStyled(text,langCode,sink,styles,1.0f,1.0,0,0,false);
    }

    public static FloatBuffer readTable(File file) throws IOException {
        return table(file.getParentFile(), file.getName());
    }

    private synchronized void speakJasmine(String text,String langCode,Sink sink)throws Exception{
        if(text==null || text.trim().isEmpty() || !sink.active())return;
        String code=LanguagePhones.language(langCode);
        boolean english="en".equals(code);
        boolean compact=code.equals("ja")||code.equals("zh")||code.equals("yue");
        boolean spoken=false;
        int gap=0;
        for(String sentence:sentences(text,english)){
            List<String> blocks=new ArrayList<>();
            split(blocks,sentence,compact?56:210);
            for(String block:blocks){
                if(!sink.active())return;
                String phones=english?phonemes(block):convertLang(block,code);
                if(phones==null)throw new IOException("Speech.init failed or no pronunciation");
                List<String> render=new ArrayList<>();
                split(render,phones,LIMIT);
                String plain=english?block.replace("Ee lye","Eli").replace("Realm Forge","RealmForge"):block;
                int words=plain.trim().split("\\s+").length;
                // There are no reliable whitespace word counts for Chinese or Japanese.
                double seconds=compact?0:Math.max(0,words/1.6-.8);
                for(String ipa:render){
                    if(!sink.active())return;
                    if(!ipa.matches(".*[\\p{L}].*"))continue;
                    for(int i=0;i<ipa.length();i++)
                        if(VOCAB.indexOf(ipa.charAt(i))<=0)throw new IOException("Unmapped phoneme");
                    if(gap>0 && spoken && !sink.write(new byte[gap*48]))return;
                    int desired=(int)Math.round(seconds*RATE*ipa.length()/Math.max(1,phones.length()));
                    byte[] pcm=samples(generate(ipa,.66f,jasmineStyles),1.0,desired);
                    if(!sink.active())return;
                    if(pcm.length>0){
                        spoken=true;
                        if(!sink.write(pcm))return;
                        gap=60;
                    }
                }
            }
            gap=800;
        }
        if(!spoken && sink.active())throw new IOException("No pronounceable text");
        if(spoken && sink.active())sink.write(new byte[800*48]);
    }

    private void speakStyled(String text,String langCode,Sink sink,FloatBuffer styles,float speed,double ratio,int clauseMs,int sentenceMs,boolean lengthen)throws Exception{
        if(text==null || text.trim().isEmpty() || !sink.active())return;
        String code=LanguagePhones.language(langCode);
        boolean english="en".equals(code);
        boolean compact=code.equals("ja")||code.equals("zh")||code.equals("yue");
        boolean spoken=false;
        int gap=0;
        for(String sentence:sentences(text,english)){
            List<String> blocks=new ArrayList<>();
            split(blocks,sentence,compact?56:210);
            for(String block:blocks){
                if(!sink.active())return;
                String phones=english?phonemes(block):convertLang(block,code);
                if(phones==null)throw new IOException("Speech.init failed or no pronunciation");
                List<String> render=new ArrayList<>();
                split(render,phones,LIMIT);
                String plain=english?block.replace("Ee lye","Eli").replace("Realm Forge","RealmForge"):block;
                int words=plain.trim().split("\\s+").length;
                double seconds=(!lengthen || compact)?0:Math.max(0,words/1.6-.8);
                for(String ipa:render){
                    if(!sink.active())return;
                    if(!ipa.matches(".*[\\p{L}].*"))continue;
                    for(int i=0;i<ipa.length();i++)
                        if(VOCAB.indexOf(ipa.charAt(i))<=0)throw new IOException("Unmapped phoneme");
                    if(gap>0 && spoken && !sink.write(new byte[gap*48]))return;
                    int desired=lengthen?(int)Math.round(seconds*RATE*ipa.length()/Math.max(1,phones.length())):0;
                    byte[] pcm=samples(generate(ipa,speed,styles),ratio,desired);
                    if(!sink.active())return;
                    if(pcm.length>0){
                        spoken=true;
                        if(!sink.write(pcm))return;
                        gap=clauseMs;
                    }
                }
            }
            gap=sentenceMs;
        }
        if(!spoken && sink.active())throw new IOException("No pronounceable text");
        if(spoken && sink.active() && sentenceMs>0)sink.write(new byte[sentenceMs*48]);
    }
    @Override public synchronized void close()throws OrtException {session.close();}
}
