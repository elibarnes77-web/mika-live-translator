// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import android.content.Context;
import android.content.res.AssetManager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** One local Jasmine instance. Use a dedicated background thread. */
public final class LocalSynth implements AutoCloseable {
    public static final int SAMPLE_RATE=24000;
    private static final String MODEL="kokoro-v1.0.int8.onnx";
    private static final String MODEL_SHA="6e742170d309016e5891a994e1ce1559c702a2ccd0075e67ef7157974f6406cb";
    private final Context app;
    private final File existingModel;
    private volatile boolean closed;
    private Speech engine;
    public interface Sink extends Speech.Sink {}

    public LocalSynth(Context context){this(context,null);}
    /** Pass the path of an already extracted original model to avoid a second copy. */
    public LocalSynth(Context context,File model){
        Context application=context.getApplicationContext();
        app=application==null?context:application;
        existingModel=model;
    }

    private static String digest(InputStream stream,OutputStream dest)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[65536];
        for(int n;(n=stream.read(buf))!=-1;){
            if(dest!=null)dest.write(buf,0,n);
            sha.update(buf,0,n);
        }
        StringBuilder result=new StringBuilder();
        for(byte b:sha.digest())result.append(Integer.toHexString((b&255)+256).substring(1));
        return result.toString();
    }
    private static boolean verified(File file,String sha)throws Exception{
        if(!file.isFile())return false;
        try(InputStream stream=new FileInputStream(file)){
            return digest(stream,null).equals(sha);
        }
    }
    private static void install(AssetManager assets,File target,String name,String sha)throws Exception{
        if(verified(target,sha))return;
        File parent=target.getParentFile();
        if(!parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory())
            throw new IOException("Cannot prepare speech directory");
        File tmp=File.createTempFile("mika-",".part",parent);
        try{
            try(InputStream in=assets.open(name,AssetManager.ACCESS_STREAMING);
                OutputStream out=new FileOutputStream(tmp)){
                if(!digest(in,out).equals(sha))throw new IOException("Incorrect speech asset: "+name);
            }
            if(!tmp.renameTo(target))throw new IOException("Cannot install "+name);
        }finally{tmp.delete();}
    }

    /** Exposes the correct directory for callers using the JNI-only API. */
    public static synchronized File prepareData(Context app)throws Exception{
        AssetManager assets=app.getAssets();
        File root=new File(app.getNoBackupFilesDir(),"mika-jasmine-multi-1");
        try(BufferedReader files=new BufferedReader(new InputStreamReader(
            assets.open("jasmine-assets.sha256",AssetManager.ACCESS_STREAMING),StandardCharsets.UTF_8))){
            String line;
            while((line=files.readLine())!=null){
                if(!line.matches("[0-9a-f]{64}  [a-zA-Z0-9][a-zA-Z0-9./_-]*")||line.contains(".."))
                    throw new IOException("Invalid Jasmine asset manifest");
                String name=line.substring(66);
                install(assets,new File(root,name),name,line.substring(0,64));
            }
        }
        return root;
    }
    public synchronized void warmUp()throws Exception{
        if(closed)throw new IllegalStateException("Closed");
        if(engine!=null)return;
        synchronized(LocalSynth.class){
            File root=prepareData(app);
            File model=existingModel;
            if(model==null){
                model=new File(root,MODEL);
                install(app.getAssets(),model,MODEL,MODEL_SHA);
            }else if(!verified(model,MODEL_SHA))throw new IOException("Expected original Kokoro v1.0 INT8 model");
            engine=new Speech(root,model);
            engine.loadImported(new File(app.getNoBackupFilesDir(),"imported-voices"));
        }
    }
    public synchronized void reloadImported()throws Exception{
        warmUp();
        engine.loadImported(new File(app.getNoBackupFilesDir(),"imported-voices"));
    }
    public synchronized void previewImported(String text,String langCode,File table,float speed,double pitch,int pauseMs,final Sink sink)throws Exception{
        if(closed||text==null||text.trim().isEmpty()||!sink.active())return;
        LanguagePhones.language(langCode);
        warmUp();
        engine.speakImported(text,langCode,table,speed,pitch,pauseMs,new Speech.Sink(){
            public boolean active(){return !closed&&sink.active();}
            public boolean write(byte[] pcm){return active()&&sink.write(pcm);}
        });
    }
    public synchronized void generate(String text,String langCode,final Sink sink)throws Exception{
        generate(text,langCode,"jasmine",sink);
    }
    public synchronized void generate(String text,String langCode,String voice,final Sink sink)throws Exception{
        if(closed||text==null||text.trim().isEmpty()||!sink.active())return;
        LanguagePhones.language(langCode);
        warmUp();
        engine.speak(text,langCode,voice,new Speech.Sink(){
            public boolean active(){return !closed&&sink.active();}
            public boolean write(byte[] pcm){return active()&&sink.write(pcm);}
        });
    }
    @Override public void close(){
        closed=true;
        synchronized(this){
            if(engine!=null){
                try{engine.close();}catch(Exception ignored){}
                engine=null;
            }
        }
    }
}
