package photo.rakurs;
import android.graphics.*;
import java.util.*;
class Grade {
 static String[] styles={"Оригинал","Янтарь","Графит","Гавань","Сумерки","Пресса","Рассвет","Хвоя","Песок","Лёд","Ночь","Ретро"};
 static String[] labels={"Стиль","Свет","Контраст","Насыщенность","Тепло","Оттенок","Тени","Света","Белая точка","Чёрная точка","Выцветание","Кривая S","Тон теней","Тон светов","Оттенок H","Насыщенность S","Яркость L","Зерно","Виньетка","Засветка","Пыль","Царапины","Смещение","Свечение","Ореол","Рамка","Цвет HSL","Красный","Зелёный","Синий"};
 static String[] frames={"Без рамки","Белая","Чёрная","Поля и дата","Параметры","Квадрат"};
 static int[][] presets={{0,0,0,0},{6,5,9,25},{0,24,-100,0},{-4,10,-16,-18},{-9,24,16,13},{4,32,-66,2},{16,-16,-24,6},{-9,9,-10,-6},{10,-5,-9,24},{8,14,-15,-24},{-24,28,-14,-13},{3,-4,-27,15}};
 static int clip(float c){return Math.max(0,Math.min(255,Math.round(c)));}
 static Bitmap render(Bitmap src,int[] v,float ratio,boolean mirror,String label,long time){
  int w=src.getWidth(),h=src.getHeight();
  if(ratio>0){w=Math.min(w,Math.round(h*ratio));h=Math.min(h,Math.round(w/ratio));}
  int frame=v[25],pad=frame==0?0:Math.max(1,w/36),extra=frame==3||frame==4?w/10:0;
  int W=w+2*pad,H=h+2*pad+extra;if(frame==5)W=H=Math.max(W,H);
  Bitmap out=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(frame==2?Color.BLACK:Color.WHITE);
  int l=(W-w)/2,t=(H-h-extra)/2;int[] row=new int[w];int[] a=presets[v[0]];float[] hsv=new float[3];
  Random rnd=new Random(82);int blur=Math.max(1,w/120);
  boolean hue=v[14]!=0||v[15]!=0||v[16]!=0;
  float[] lut=new float[256];
  for(int i=0;i<256;i++){
   float f=i/255f,d=1-f;
   lut[i]=(i-128)*(1+(a[1]+v[2])*.008f)+128+(a[0]+v[1])*1.15f+
    d*d*(v[6]*.85f+v[9]*.6f+v[10]*.68f)+f*f*(v[7]*.85f+v[8]*.6f)+v[11]*(f-.5f)*f*d*7;
  }
  for(int y=0;y<h;y++){
   src.getPixels(row,0,w,(src.getWidth()-w)/2,y+(src.getHeight()-h)/2,w,1);
   if(mirror)for(int x=0;x<w/2;x++){int tmp=row[x];row[x]=row[w-x-1];row[w-x-1]=tmp;}
   float fy=y/(float)h-.5f;
   float glow=0;
   for(int x=w-1;x>=0;x--){
    int col=row[x],r=col>>16&255,g=col>>8&255,b=col&255;
    if(hue){
     Color.RGBToHSV(r,g,b,hsv);
     float diff=Math.abs(hsv[0]-v[26]*60);float weight=v[26]==6?1:Math.max(0,1-Math.min(diff,360-diff)/60);
     float L=hsv[2]*(1-hsv[1]/2),S=L<=0||L>=1?0:(hsv[2]-L)/Math.min(L,1-L);
     L=Shot.clip(L+v[16]*weight*.004f,0,1);S=Shot.clip(S*(1+v[15]*weight*.01f),0,1);
     hsv[0]=(hsv[0]+360+weight*v[14]*1.8f)%360;hsv[2]=L+S*Math.min(L,1-L);hsv[1]=hsv[2]==0?0:2*(1-L/hsv[2]);
     col=Color.HSVToColor(hsv);r=col>>16&255;g=col>>8&255;b=col&255;
    }
    int lum=(3*r+6*g+b)/10;float f=lum/255f,fx=x/(float)w-.5f;
    glow=glow*(1-1f/blur)+Math.max(lum-165,0)/(float)blur;
    float warm=(v[4]+a[3]+v[12]*(1-f)+v[13]*f)*.55f;
    float sat=Math.max(0,1+(v[3]+a[2])*.01f);
    float base=lut[lum]-v[18]*Math.max(0,(fx*fx+fy*fy)-.07f)*3+glow*v[23]*.012f;
    if(v[17]!=0)base+=(rnd.nextFloat()-.5f)*v[17]*.65f;
    float leak=v[19]*(.5f-fx)*(.5f-fx)*(.7f+fy);
    float R=base+(r-lum)*sat+warm+leak*1.6f+glow*v[24]*.016f+r*v[27]*.004f;
    float G=base+(g-lum)*sat-v[5]*.55f+leak*.52f+g*v[28]*.004f;
    float B=base+(b-lum)*sat-warm+b*v[29]*.004f;
    if(v[22]!=0){
     int q=row[Math.max(0,x-blur*2)];float k=v[22]*.004f;
     R+=( (q>>16&255)-R)*k;G+=((q>>8&255)-G)*k;B+=((q&255)-B)*k;
    }
    row[x]=Color.rgb(clip(R),clip(G),clip(B));
   }
   out.setPixels(row,0,w,l,t+y,w,1);
  }
  Paint p=new Paint(1);c.save();c.clipRect(l,t,l+w,t+h);p.setColor(0x75fff9eb);
  for(int i=0;i<v[20]*4;i++)c.drawCircle(l+rnd.nextInt(w),t+rnd.nextInt(h),w*rnd.nextFloat()*.003f,p);
  p.setStrokeWidth(Math.max(1,w*.0006f));
  for(int i=0;i<v[21]/4;i++){float x=l+rnd.nextInt(w),y=t+rnd.nextInt(h);c.drawLine(x,y,x+w*.008f,y+h*rnd.nextFloat(),p);}
  c.restore();
  if(extra>0){p.setColor(Color.BLACK);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(w*.029f);
   String line=frame==3?new java.text.SimpleDateFormat("dd.MM.yyyy  HH:mm",Locale.US).format(new Date(time)):label;
   p.setTextSize(Math.min(w*.029f,w*.9f*p.getTextSize()/Math.max(1,p.measureText(line))));c.drawText(line,W/2f,H-pad-extra*.32f,p);}
  return out;
 }
}
