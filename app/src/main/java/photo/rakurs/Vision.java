package photo.rakurs;
import android.content.res.AssetManager;
import android.util.Log;
import org.tensorflow.lite.Interpreter;
import java.io.*;
import java.nio.*;

final class Vision {
    private final AssetManager assets;
    private Interpreter nima,det,detail;
    private boolean nimaFailed;volatile float preferClose,preferSide;
    private final ByteBuffer scene=allocate(224*224*12);
    final Perception ai;
    Vision(AssetManager a){assets=a;ai=new Perception(a);}
    private static ByteBuffer allocate(int n){return ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder());}
    private Interpreter load(String name)throws IOException{
        try(InputStream in=assets.open(name+".tflite")){
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            byte[] buf=new byte[32768];int n;
            while((n=in.read(buf))!=-1)data.write(buf,0,n);
            ByteBuffer b=allocate(data.size());b.put(data.toByteArray());b.rewind();
            return new Interpreter(b,new Interpreter.Options().setNumThreads(3));
        }
    }
    float crop(int[] pix,int w,int h,float scale,float cx,float cy,float dx,float dy){
        scene.clear();
        for(int y=0;y<224;y++){
            int row=(int)((cy+(y-111.5f)*dy/224/scale)*h)*w;
            for(int x=0;x<224;x++){
                int c=pix[row+(int)((cx+(x-111.5f)*dx/224/scale)*w)];
                scene.putFloat((c>>16&255)/127.5f-1);
                scene.putFloat((c>>8&255)/127.5f-1);
                scene.putFloat((c&255)/127.5f-1);
            }
        }
        float[][] out=new float[1][10];scene.rewind();nima.run(scene,out);
        float sum=0;for(int i=0;i<10;i++)sum+=out[0][i]*(i+1);
        return sum;
    }
    void close(){ai.close();if(detail!=null)detail.close();if(det!=null)det.close();if(nima!=null)nima.close();}
    static final String[] names="Кадр,Велосипед,Машина,Мотоцикл,Самолёт,Автобус,Поезд,Грузовик,Лодка,Светофор,Гидрант,Деталь,Знак,Паркомат,Скамья,Птица,Кошка,Собака,Лошадь,Овца,Корова,Слон,Медведь,Зебра,Жираф,Деталь,Рюкзак,Зонт,Деталь,Деталь,Сумка,Галстук,Чемодан,Фрисби,Лыжи,Сноуборд,Мяч,Змей,Бита,Перчатка,Скейт,Доска,Ракетка,Бутылка,Деталь,Бокал,Чашка,Вилка,Нож,Ложка,Миска,Банан,Яблоко,Сэндвич,Апельсин,Брокколи,Морковь,Хот-дог,Пицца,Пончик,Торт,Стул,Диван,Растение,Кровать,Деталь,Стол,Деталь,Деталь,Сантехника,Деталь,Телевизор,Ноутбук,Мышь,Пульт,Клавиатура,Телефон,Микроволновка,Духовка,Тостер,Раковина,Холодильник,Деталь,Книга,Часы,Ваза,Ножницы,Игрушка,Фен,Щётка".split(",");
    static class Hit {
        float x,y,size,confidence,width,height;int type;
        Hit(float[] b,int id,float score){width=b[3]-b[1];height=b[2]-b[0];x=(b[1]+b[3])/2;y=(b[0]+b[2])/2;size=Math.max(b[2]-b[0],b[3]-b[1]);type=id;confidence=score;}
    }
    java.util.List<Hit> detect(int[] p,boolean second){
        java.util.List<Hit> hits=new java.util.ArrayList<>();
        try{
            if(second&&det==null)det=load("objects");
            if(!second&&detail==null)detail=load("detail");
            Interpreter model=second?det:detail;
            int side=second?300:320,n=second?10:25;
            ByteBuffer a=allocate(side*side*3);
            for(int y=0;y<side;y++)for(int x=0;x<side;x++){
                int c=p[y*448/side*336+x*336/side];a.put((byte)(c>>16)).put((byte)(c>>8)).put((byte)c);
            }
            float[][][] boxes=new float[1][n][4];float[][] ids=new float[1][n],scores=new float[1][n];float[] count=new float[1];
            java.util.Map<Integer,Object> map=new java.util.HashMap<>();
            map.put(0,boxes);map.put(1,ids);map.put(2,scores);map.put(3,count);a.rewind();
            model.runForMultipleInputsOutputs(new Object[]{a},map);
            for(int i=0;i<Math.min(n,count[0]);i++){
                Hit h=new Hit(boxes[0][i],(int)ids[0][i],scores[0][i]);
                if(h.type>0&&h.type<names.length&&h.size>.055&&h.confidence>=(second?.42f:.32f))hits.add(h);
            }
        }catch(Exception|LinkageError e){Log.w("Rakurs","Detector",e);}
        return hits;
    }
    Shot[] rank(int[] p,int mode,float start,boolean lite){return rank(p,mode,start,lite,4,1,1);}
    Shot[] rank(int[] p,int mode,float start,boolean lite,float limit,float dx,float dy){
        ai.analyze(p,lite);
        boolean wide=mode==1||mode==0&&ai.plan<0;
        if(nima==null&&!nimaFailed)try{nima=load("nima");}catch(Exception|LinkageError e){nimaFailed=true;}
        java.util.ArrayList<Shot> pool=new java.util.ArrayList<>();
        java.util.List<Hit> hits=mode==1?java.util.Collections.emptyList():detect(p,false);
        java.util.List<Hit> check=mode==1||lite?java.util.Collections.emptyList():detect(p,true);
        Scene full=Scene.inspect(p,336,448,new Shot(.5f,.5f,1,""),dx,dy);
        float cap=Math.max(start,Math.min(limit,full.light<46||full.edges<2?2f:limit));
        float min=start/cap;
        Shot accent=Shot.accent(p);
        boolean sunset=full.hot>.0015f&&full.hot<.09f&&full.sky>.05f;
        boolean skyline=full.sky>.19f&&full.low>full.high*1.6f;

        if(accent!=null)pool.add(accent);if(mode!=1)Composition.accents(p,pool);
        pool.add(new Shot(.5f,.5f,1,"Общий план"));
        for(Hit h:hits){
            if(h.size>.72||h.confidence<.38)continue;
            boolean agree=false;
            for(Hit a:check)if(a.type==h.type&&Math.hypot(a.x-h.x,a.y-h.y)<.13){agree=true;break;}
            if(!agree&&h.confidence<.45)continue;
            for(float margin:new float[]{1.32f,1.72f}){
                float scale=Math.max(h.width/dx,h.height/dy)*margin;
                Shot q=new Shot(h.x,h.y,scale,agree||h.confidence>.62?names[h.type]:"Объект");
                q.value=(agree?.66f:.34f)*h.confidence+(mode==2?.35f:.1f);
                pool.add(q);
            }
            if(h.size<.4f){
                float scale=Math.max(h.width/dx,h.height/dy)*2.12f;
                Shot third=new Shot(h.x+(h.x<.5f?1:-1)*scale*dx*.155f,h.y+(h.y<.5f?1:-1)*scale*dy*.12f,scale,"Объект и фон");
                third.value=h.confidence*.65f;pool.add(third);
            }
            if(pool.size()>13)break;
        }
        // Keep the strongest framing at each scale, then let NIMA compare the shortlist.
        for(float desired:new float[]{1.3f,1.7f,2.1f,2.6f,3.2f,4f,5f}){
            float size=start/desired;
            if(size>=.97f||desired>cap+.01||mode==1&&desired>2.6f)continue;
            if(sunset){
                float hx=full.hotX,hy=full.hotY; if(full.peakX>.89f&&Math.abs(full.peakY-hy)<.09f)hx=Math.max(hx,full.peakX-.025f); Shot glow=new Shot(hx+(hx<.5f?.16f:-.16f)*size,hy-.19f*size,size,"Тёплый свет");
                glow.value=.47f;pool.add(glow);
            }
            if(skyline){
                for(float x:new float[]{.33f,.5f,.67f}){
                    Shot q=new Shot(x,.72f,size,"Линия горизонта");q.value=.18f;pool.add(q);
                }
            }
            Shot best=null;float bestScore=-100;
            for(int iy=0;iy<=6;iy++)for(int ix=0;ix<=6;ix++){
                float x=size/2+ix*(1-size)/6,y=size/2+iy*(1-size)/6;
                Shot q=new Shot(x,y,size,desired>=2.6?"Деталь":"Средний план");
                Scene s=Scene.inspect(p,336,448,q,dx,dy);
                float score=s.bias()+Math.min(.26f,s.deviation/250)+Math.min(.12f,s.chroma/540)
                    -.35f*(float)Math.hypot(x-.5,y-.5)-Math.max(0,s.edges-34)*.007f;
                if(s.edges<3||s.deviation<18)score-=.6f;
                if(score>bestScore){bestScore=score;best=q;}
            }
            pool.add(best);pool.add(new Shot(.5f,.5f,size,desired>=2.6?"Крупный план":"По центру"));
            if(accent!=null){
                Shot q=new Shot(accent.x,accent.y,size,accent.title);
                q.value=accent.value*.78f;pool.add(q);
            }
        }
        java.util.ArrayList<Shot> shortlist=new java.util.ArrayList<>();
        for(Shot raw:pool){
            float actual=Scene.zoom(start,Math.max(min,raw.size),cap);
            Shot q=new Shot(raw.x,raw.y,start/actual,raw.title);
            Scene s=q.region=Scene.inspect(p,336,448,q,dx,dy);
            float target=mode==1?1.65f:mode==2?3.3f:2.55f;
            if(mode==0)target=ai.plan<0?1.95f:ai.plan>0?3.05f:target;
            float prior=.61f-.93f*Math.abs((float)Math.log(actual/Math.min(cap,target)));
            if(full.light<46||full.edges<2)prior*=.36f;
            q.value=raw.value+s.bias()+prior+Math.min(.13f,s.deviation/400);
            if(mode!=1&&s.warm>.04&&s.warm<.6&&s.deviation>32)q.value+=.09f;
            if(s.edges<2||s.deviation<16)q.value-=.78f;
            q.value+=.24f*s.coverage+Composition.structure(p,q,dx,dy);
            q.value+=preferClose*(.65f-q.size)*.68f+preferSide*((float)Math.hypot(q.x-.5,q.y-.5)-.2f)*.82f;
            if(actual>2.6f&&s.edges<9)q.value-=.17f*(actual-2.6f);
            if(s.white>.13f||s.black>.4f)q.value-=.2f;
            if(s.coverage<.26f&&s.deviation<50)q.value-=.55f;
            if(mode!=2){
                if(sunset){
                    if((full.peak>210&&s.peak<full.peak-14)||s.hot<.002||s.hot*q.size*q.size<full.hot*.55f)q.value-=.55f;
                    else q.value+=.45f-.85f*Math.abs(s.hotY-.68f)-.8f*Math.abs(Math.abs(s.hotX-.5f)-.18f);
                }
                if(skyline&&s.high>.015f&&s.sky>.14f&&s.low>.05f&&s.coverage>.5f)q.value+=.12f;
                if(skyline&&s.low<.035f)q.value-=.85f;
                if(skyline&&s.sky>.08&&s.sky<.47&&s.low>.055)q.value+=.27f;
            }
            float strongest=0;
            for(Hit h:hits){
                if(h.confidence<.41||h.size>.72)continue;
                float ux=(h.x-q.x)/q.size,uy=(h.y-q.y)/q.size;
                float rx=(Math.abs(ux)+h.width/(2*q.size))/dx,ry=(Math.abs(uy)+h.height/(2*q.size))/dy;
                if(rx<.48&&ry<.48){
                    float off=Math.max(Math.abs(ux/dx),Math.abs(uy/dy));
                    if(off>.11f&&off<.195f)q.value+=.075f;
                    float fraction=Math.max(h.width/dx,h.height/dy)/q.size;
                    float reward=h.confidence*(1-Math.abs(fraction-.64f));
                    if(reward>strongest){strongest=reward;q.focusX=.5f+ux;q.focusY=.5f+uy;}
                }else if(Math.abs(ux)<.5*dx&&Math.abs(uy)<.5*dy&&h.size<q.size*1.25)q.value-=.44f*h.confidence;
                else if(h.size<q.size*.65&&Math.abs(ux)-h.width/(2*q.size)<.48*dx&&Math.abs(uy)-h.height/(2*q.size)<.48*dy)q.value-=.16f*h.confidence;
            }
            if(ai.depth!=null)q.value+=ai.depth.score(q,dx,dy,wide);
            q.value+=strongest*.66f;
            if(accent!=null&&s.warm>.035&&s.warm<.6)q.value+=.16f;
            shortlist.add(q);
        }
        shortlist.sort((a,b)->Float.compare(b.value,a.value));
        java.util.ArrayList<Shot> ranked=new java.util.ArrayList<>();
        for(Shot q:shortlist){
            boolean near=false;for(Shot a:ranked)if(Math.hypot(a.x-q.x,a.y-q.y)+Math.abs(a.size-q.size)<.065)near=true;
            if(near)continue;
            if(nima!=null&&!nimaFailed)try{float score=crop(p,336,448,1/q.size,q.x,q.y,dx,dy);
                q.value+=.56f*Shot.clip(score-4.5f,-1.7f,1.7f);
            }catch(Exception|LinkageError e){nimaFailed=true;}
            ranked.add(q);if(ranked.size()>=(lite?6:16))break;
        }
        ranked.sort((a,b)->Float.compare(b.value,a.value));
        java.util.ArrayList<Shot> selected=new java.util.ArrayList<>();
        Shot winner=ranked.get(0);selected.add(winner);
        while(selected.size()<3){
            Shot alt=null;float best=-100;
            for(Shot q:ranked)if(!selected.contains(q)){
                float distance=1;
                for(Shot a:selected)distance=Math.min(distance,Composition.distance(q,a));
                float quality=q.value+Math.min(.56f,distance)*1.25f;
                if(distance>.14f&&quality>best){best=quality;alt=q;}
            }
            if(alt==null)break;
            selected.add(alt);
        }
        for(Shot q:selected)q.lock(p);
        return selected.toArray(new Shot[0]);
    }
}
