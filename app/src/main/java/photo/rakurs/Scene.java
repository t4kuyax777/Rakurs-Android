package photo.rakurs;
final class Scene {
 float peak,peakX,peakY,coverage,low,high,sky,hot,hotX,hotY;float deviation,chroma,light,white,black,warm,green,blue,edges,clutter,thirds;
 static Scene inspect(int[] p,int w,int h,Shot q){
  return inspect(p,w,h,q,1,1);}
 static Scene inspect(int[] p,int w,int h,Shot q,float fx,float fy){
  Scene s=new Scene();int n=0;int[] tiles=new int[16];float weight=0;
  int width=Math.max(1,(int)(w*q.size*fx)),height=Math.max(1,(int)(h*q.size*fy));
  int x0=Math.max(0,Math.min(w-width,(int)(q.x*w)-width/2)),y0=Math.max(0,Math.min(h-height,(int)(q.y*h)-height/2));
  for(int y=0;y<height;y+=2)for(int x=0;x<width;x+=2){
   int i=(y0+y)*w+x0+x,c=p[i],a=Shot.light(c),r=c>>16&255,g=c>>8&255,b=c&255;n++;
   s.deviation+=a*a;s.chroma+=Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b));s.light+=a;
   if(y<height*.55&&b>r+25&&b>75)s.sky++;
   if(r>210&&r-b>55&&g>110&&a>s.peak){s.peak=a;s.peakX=x/(float)width;s.peakY=y/(float)height;}
   if(r>216&&g>97&&b<136&&r-b>102){s.hot++;s.hotX+=x;s.hotY+=y;}if(a>242)s.white++;if(a<20)s.black++;
   if(r-b>46&&r>145&&g>70)s.warm++;if(g>r+10&&g>b+14)s.green++;if(b-r>34&&b>104)s.blue++;
   if(x+2>=width||y+2>=height)continue;
   int edge=Math.min(100,Math.abs(a-Shot.light(p[i+2]))+Math.abs(a-Shot.light(p[i+2*w])));
   if(edge>24){tiles[(4*y/height)*4+4*x/width]++;if(y>height*.55)s.low++;else s.high++;}
   s.edges+=edge;float e=Math.max(0,edge-24);weight+=e;
   float u=(float)x/width,v=(float)y/height;
   if(u<.065||u>.935||v<.065||v>.935)s.clutter+=e;
   if(Math.abs(Math.abs(u-.5)-1./6)<.08&&Math.abs(Math.abs(v-.5)-1./6)<.08)s.thirds+=e;
  }
  for(int tile:tiles)if(tile>n*.0025)s.coverage+=.0625f;
  s.low/=n;s.high/=n;s.sky/=n;
  if(s.hot>0){s.hotX/=s.hot*width;s.hotY/=s.hot*height;}s.hot/=n;
  s.light/=n;s.deviation=(float)Math.sqrt(Math.max(0,s.deviation/n-s.light*s.light));s.chroma/=n;s.white/=n;s.black/=n;s.green/=n;s.blue/=n;s.warm/=n;s.edges/=n;
  s.thirds/=Math.max(1,weight);s.clutter/=Math.max(1,weight);return s;
 }
 float bias(){return .45f*thirds-.52f*clutter-.9f*white-.42f*black+Math.min(.1f,edges/150);}
 float ev(){return white>.12f?-.9f:white>.035f||light>184?-.5f:light<75&&white<.008f?.5f:0;}
 int[] grade(){
  int[] a=new int[30];
  boolean sunset=warm>.07&&light<165;
  a[1]=Math.round(Shot.clip((114-light)*.13f,-8,10));
  a[2]=Math.round(Shot.clip((54-deviation)*.32f,-4,10));
  a[3]=Math.round(Shot.clip((58-chroma)*.22f,-6,12));
  a[4]=sunset?5:blue>.22?-2:1;
  a[6]=black>.08?15:light<90?9:4;
  a[7]=white>.025?-22:light>155?-14:-6;
  a[11]=deviation<66?11:3;
  a[12]=sunset?-6:-2;a[13]=sunset?8:3;
  a[18]=sunset?8:4;return a;
 }
 static float zoom(float start,float size,float max){
  if(start>=max)return start;
  return Math.max(start,Math.min(max,Math.round(start/size*10)/10f));
 }
 static float difference(int[] a,int[] b){
  if(a==null||b==null)return 255;int sum=0,n=0;
  for(int y=8;y<448;y+=16)for(int x=8;x<336;x+=16){int i=y*336+x;sum+=Math.abs(Shot.light(a[i])-Shot.light(b[i]));n++;}
  return sum/(float)n;
 }
}
