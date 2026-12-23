package photo.rakurs;
import android.content.res.AssetManager;
import android.util.Log;
import org.tensorflow.lite.Interpreter;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;

final class Perception {
    private final AssetManager assets;
    private static final int N=256*256;
    private OrtEnvironment env;
    private OrtSession clip;
    private Interpreter midas;
    private ByteBuffer weights;
    private final List<String> labels=new ArrayList<>();
    private float[][] bank;
    volatile String status="Нажмите ✦ для анализа сцены.";
    Depth depth;
    int plan;
    Perception(AssetManager a){assets=a;}
    private static ByteBuffer buffer(int n){return ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());}
    private ByteBuffer model(String name)throws IOException{
        try(InputStream in=assets.open(name,AssetManager.ACCESS_STREAMING)){
            ByteBuffer b=buffer(in.available());
            byte[] chunk=new byte[32768];int length;
            while((length=in.read(chunk))!=-1)b.put(chunk,0,length);
            if(b.hasRemaining())throw new EOFException(name);
            b.rewind();return b;
        }
    }
    private void initClip()throws Exception{
        labels.clear();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(assets.open("labels.txt"),"UTF-8"));
            DataInputStream data=new DataInputStream(new BufferedInputStream(assets.open("labels.bin")))){
            String s;while((s=r.readLine())!=null)labels.add(s);
            bank=new float[labels.size()][512];
            for(float[] row:bank)for(int k=0;k<512;k++)row[k]=data.readFloat();
        }
        env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions o=new OrtSession.SessionOptions()){
            o.setIntraOpNumThreads(2);o.setInterOpNumThreads(1);
            clip=env.createSession(model("mobileclip.onnx"),o);
        }
    }
    private String classify(FloatBuffer rgb)throws Exception{
        if(clip==null)initClip();
        try(OnnxTensor t=OnnxTensor.createTensor(env,rgb,new long[]{1,3,256,256});
            OrtSession.Result result=clip.run(Collections.singletonMap("pixel_values",t))){
            float[] vector=((float[][])result.get(0).getValue())[0];
            float norm=0;for(float x:vector)norm+=x*x;
            float best=-2,second=-2;int index=-1;
            for(int i=0;i<bank.length;i++){
                float dot=0;for(int j=0;j<512;j++)dot+=vector[j]*bank[i][j];
                float score=dot/(float)Math.sqrt(norm);
                if(score>best){second=best;best=score;index=i;}
                else second=Math.max(second,score);
            }
            if(index<0||best<.19f||best-second<.009f)return "сцена неоднозначна";
            String name=labels.get(index);
            switch(name){
                case "Закат":case "Горы":case "Лес":case "У воды":case "Море":case "Пальмы":
                case "Архитектура":case "Улица":case "Ночной город":case "Небо":case "Дорога":
                case "Снег":case "Пейзаж":case "Интерьер":plan=-1;break;
                case "Автомобиль":case "Цветы":case "Зелень":case "Деталь интерьера":
                case "Еда":case "Животное":case "Птица":case "Предмет":case "Детали":plan=1;break;
            }
            return name;
        }
    }
    void analyze(int[] pixels,boolean hot){
        plan=0;depth=null;
        if(hot){status="Из-за нагрева MobileCLIP и MiDaS временно отключены.";return;}
        status="Идёт анализ…";
        FloatBuffer rgb=buffer(N*12).asFloatBuffer();
        ByteBuffer input=buffer(N*12);
        for(int i=0;i<N;i++){
            int c=pixels[(i/256*448/256)*336+i%256*336/256];
            for(int k=0;k<3;k++){
                int v=c>>(16-8*k)&255;
                rgb.put(i+k*N,v/255f);input.putFloat((v-115)/58f);
            }
        }
        String label="недоступна",layer="недоступна";
        try{label=classify(rgb);}catch(Exception|LinkageError e){Log.w("Rakurs","MobileCLIP",e);}
        try{
            if(midas==null){
                weights=model("midas.tflite");
                midas=new Interpreter(weights,new Interpreter.Options().setNumThreads(2));
            }
            ByteBuffer out=buffer(N*4);input.rewind();midas.run(input,out);out.rewind();
            float[] values=new float[N];out.asFloatBuffer().get(values);
            for(float v:values)if(!Float.isFinite(v))throw new IOException("depth");
            depth=new Depth(values);
            layer=depth.valid()?"карта глубины готова":"слабая разница глубин";
        }catch(Exception|LinkageError e){Log.w("Rakurs","MiDaS",e);}
        status="MobileCLIP · "+label+"\nMiDaS · "+layer;
    }
    void close(){
        if(midas!=null)midas.close();
        if(clip!=null)try{clip.close();}catch(OrtException e){Log.w("Rakurs","close",e);}
    }
}
