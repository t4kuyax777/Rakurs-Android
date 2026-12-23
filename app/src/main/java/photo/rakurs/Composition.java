package photo.rakurs;
import java.util.*;
final class Composition {
 // Spatially grouped colour accents, independent of object class.
 static void accents(int[] rgb,List<Shot> pool){
  final int w=42,h=56;
  int[] tag=new int[w*h],queue=new int[w*h];
  for(int j=0;j<h;j++)for(int i=0;i<w;i++){
   int c=rgb[(8*j+4)*336+i*8+4],r=c>>16&255,g=c>>8&255,b=c&255;
   tag[j*w+i]=r>135&&r-g>30&&r-b>45?1:g-r>11&&g-b>15&&g>53?2:b>120&&b-g>26&&b-r>45?3:0;
  }
  ArrayList<Shot> regions=new ArrayList<>();
  for(int seed=0;seed<tag.length;seed++){
   int key=tag[seed];if(key==0)continue;
   int count=1,lo=w,hi=0,top=h,bottom=0;tag[seed]=0;queue[0]=seed;
   for(int t=0;t<count;t++){
    int u=queue[t]%w,v=queue[t]/w;lo=Math.min(lo,u);hi=Math.max(hi,u);top=Math.min(top,v);bottom=Math.max(bottom,v);
    for(int y=Math.max(0,v-1);y<=Math.min(v+1,h-1);y++)for(int x=Math.max(0,u-1);x<=Math.min(u+1,w-1);x++){
     int k=y*w+x;if(tag[k]==key){tag[k]=0;queue[count++]=k;}
    }
   }
   float span=Math.max((hi-lo+1f)/w,(bottom-top+1f)/h);
   if(count<23||span>.48||top==0||bottom==h-1||lo==0||hi==w-1)continue;
   float density=(float)count/((hi-lo+1)*(bottom-top+1));
   if(density<.35)continue;
   Shot q=new Shot((lo+hi+1f)/(2*w),(top+bottom+1f)/(2*h),span*1.65f+.035f,key==1?"Тёплый акцент":key==2?"Зелень":"Оттенки синего");
   q.value=.32f*density+Math.min(.32f,count*.004f);regions.add(q);
  }
  regions.sort((a,b)->Float.compare(b.value,a.value));
  for(int i=0;i<Math.min(3,regions.size());i++)pool.add(regions.get(i));
 }
 static float structure(int[] p,Shot q,float dx,float dy){
  int w=Math.max(12,(int)(336*q.size*dx)),h=Math.max(12,(int)(448*q.size*dy));
  int x0=Math.max(0,Math.min(336-w,(int)(336*q.x)-w/2)),y0=Math.max(0,Math.min(448-h,(int)(448*q.y)-h/2));
  float[] rows=new float[24];float mirror=0,border=0,inside=0,near=0,far=0;
  for(int j=0;j<24;j++)for(int i=0;i<24;i++){
   int u=x0+(int)((i+.5)*w/24),v=y0+(int)((j+.5)*h/24),k=v*336+u;
   int a=Shot.light(p[k]),b=Shot.light(p[v*336+2*x0+w-1-u]);
   mirror+=Math.abs(a-b);
   int f=Math.abs(a-Shot.light(p[Math.max(y0,v-h/24)*336+u]));
   float g=Math.min(100,f+Math.abs(a-Shot.light(p[v*336+Math.max(x0,u-w/24)])));
   rows[j]+=f;
   if(i<2||j<2||i>=22||j>=22)border+=g;else inside+=g;
   if(j<10)far+=g;else if(j>=14)near+=g;
  }
  float strongest=0;int line=0;
  for(int j=2;j<22;j++)if(rows[j]>strongest){strongest=rows[j];line=j;}
  float horizon=strongest>450?.16f*Math.max(0,1-Math.min(Math.abs(line-8),Math.abs(line-16))*.22f):0;
  float symmetry=q.region.deviation>32?.13f*Math.max(0,1-mirror/(576*29)):0;
  float separation=.16f*Shot.clip((inside/400-border/176)/26,-1,1);
  float depth=near>3200&&far<near*.75f?.065f:0;
  return horizon+symmetry+separation+depth;
 }
 static float distance(Shot a,Shot b){
  return (float)Math.hypot(a.x-b.x,a.y-b.y)+.4f*Math.abs((float)Math.log(a.size/b.size));
 }
}
