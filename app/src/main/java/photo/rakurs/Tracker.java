package photo.rakurs;


/** Track a fixed reference across exposure changes, pan and changing lens scale.
 * The reference is never overwritten by a low confidence observation. */
final class Tracker {
 static final int W=336,H=448,N=15;
 final int[] ref=new int[N*N], xs=new int[N],ys=new int[N];
 final float span;
 float x,y,scale=1,vx,vy,best,bx,by,bs;
 int lost;
 Tracker(int[] rgb,float u,float v,float size){
  span=Math.max(.1f,size)*.76f;
  x=Math.round(u*W);y=Math.round(v*H);
  offsets(1);
  for(int j=0;j<N;j++)for(int i=0;i<N;i++)ref[j*N+i]=Shot.light(rgb[clamp((int)y+ys[j],H)*W+clamp((int)x+xs[i],W)]);
 }
 static int clamp(int x,int max){return Math.max(0,Math.min(max-1,x));}
 void offsets(float mag){
  for(int i=0;i<N;i++){
   float t=(i-7)*span*mag/14;
   xs[i]=Math.round(t*W);ys[i]=Math.round(t*H);
  }
 }
 // Normalized correlation cancels a global change in brightness or contrast.
 float score(int[] rgb,int u,int v,int stride){
  int a=0,b=0,aa=0,bb=0,ab=0,n=0;
  for(int j=0;j<N;j+=stride){
   int row=v+ys[j];if(row<0||row>=H)continue;row*=W;
   for(int i=0;i<N;i+=stride){
    int col=u+xs[i];if(col<0||col>=W)continue;
    int r=ref[j*N+i],s=Shot.light(rgb[row+col]);
    a+=r;b+=s;aa+=r*r;bb+=s*s;ab+=r*s;n++;
   }
  }
  if(n<(stride==1?83:23))return -1;
  double va=aa-(double)a*a/n,vb=bb-(double)b*b/n;
  if(va<16*n||vb<16*n)return -1;
  return (float)((ab-(double)a*b/n)/Math.sqrt(va*vb));
 }
 void scan(int[] rgb,float cx,float cy,float z,int radius,int step,int stride,float px,float py,float expected){
  offsets(z);
  float zoomCost=.115f*Math.abs((float)Math.log(z/expected));
  for(int v=Math.round(cy)-radius;v<=Math.round(cy)+radius;v+=step){
   if(v<0||v>=H)continue;
   for(int u=Math.round(cx)-radius;u<=Math.round(cx)+radius;u+=step){
    if(u<0||u>=W)continue;
    float dx=u-px,dy=v-py;
    float cost=Math.min(.13f,(float)Math.sqrt(dx*dx+dy*dy)*(lost>0?.00042f:.0018f));
    float result=score(rgb,u,v,stride)-cost-zoomCost;
    if(result>best){best=result;bx=u;by=v;bs=z;}
   }
  }
 }
 // Nine independent local regions vote for the final translation.
 int votes(int[] rgb){
  offsets(bs);int agree=0,valid=0;
  for(int j=0;j<=10;j+=5)for(int i=0;i<=10;i+=5){
   int a=0,b=0,aa=0,bb=0,ab=0,n=0;
   for(int r=j;r<j+5;r++)for(int c=i;c<i+5;c++){
    int u=(int)bx+xs[c],v=(int)by+ys[r];if(u<0||u>=W||v<0||v>=H)continue;
    int l=ref[r*N+c],m=Shot.light(rgb[v*W+u]);
    a+=l;b+=m;aa+=l*l;bb+=m*m;ab+=l*m;n++;
   }
   if(n<15||aa*n-a*a<25*n*n)continue;
   valid++;
   if(bb*n-b*b>9*n*n&&ab*n-a*b>.50*Math.sqrt((double)(aa*n-a*a)*(bb*n-b*b)))agree++;
  }
  return valid>=3?agree:3;
 }
 boolean update(int[] rgb,float expected,float panX,float panY){
  float ratio=expected/scale;
  float px=Shot.clip(W/2+(x-W/2)*ratio+vx*.5f+panX,0,W-1);
  float py=Shot.clip(H/2+(y-H/2)*ratio+vy*.5f+panY,0,H-1);
  boolean wide=lost>0&&(lost<=2||lost%4==0);
  best=-5;bs=expected;bx=px;by=py;
  int radius=wide?240:56,step=wide?8:4;
  float cx=wide?W/2:px,cy=wide?H/2:py;
  scan(rgb,cx,cy,expected,radius,step,2,px,py,expected);
  if(best<.8f||Math.abs(ratio-1)>.05){
   scan(rgb,cx,cy,expected*.89f,radius,step,2,px,py,expected);
   scan(rgb,cx,cy,expected*1.11f,radius,step,2,px,py,expected);
   if(Math.abs(ratio-1)>.12)scan(rgb,x,y,scale,48,4,2,px,py,expected);
  }
  float sx=bx,sy=by,sz=bs;best=-5;
  for(float z:new float[]{sz,sz*.95f,sz*1.05f,expected})scan(rgb,sx,sy,z,step,1,1,px,py,expected);
  if(best<(lost>1?.60f:.49f)||votes(rgb)<3){lost++;vx=vy=0;return false;}
  vx=Shot.clip(bx-(W/2+(x-W/2)*ratio),-36,36);
  vy=Shot.clip(by-(H/2+(y-H/2)*ratio),-36,36);
  if(lost>0)vx=vy=0;
  x=bx;y=by;scale=bs;lost=0;return true;
 }
}
