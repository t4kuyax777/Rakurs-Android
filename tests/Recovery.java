package photo.rakurs;
import java.util.*;
final class Recovery {
 static int[] frame(int x,int y,float z,int brightness,int occlusion){
  int[] p=new int[336*448];
  for(int j=0;j<448;j++)for(int i=0;i<336;i++){
   double a=(i-x)/z,b=(j-y)/z;
   int t=(int)(105+24*Math.sin(a*.12+b*.28)+45*Math.sin(a*.19)*Math.cos(b*.15)+25*Math.sin(a*.032-b*.09));
   if(Math.abs(a)>64||Math.abs(b)>86)t=33;
   if(occlusion==2||(occlusion==1&&a< -28))t=79;
   p[j*336+i]=Math.min(255,t+brightness)*65793;
  }return p;
 }
 static int total;
 static void ok(boolean b){if(!b)throw new AssertionError("case "+(total+1));total++;}
 static void expect(Shot s,int x,int y,float z,int light,int occ){
  s.track(frame(x,y,z,light,occ),z,0,0);
  ok(s.misses==0&&Math.hypot(s.x*336-x,s.y*448-y)<6);
 }
 public static void main(String[] args){
  Shot s=new Shot(.5f,.5f,.42f,"");s.lock(frame(168,224,1,0,0));
  expect(s,193,210,1,35,0);expect(s,205,192,1,44,1);
  s.track(frame(180,190,1,0,2));ok(s.misses>0);
  expect(s,96,274,1,15,0);
  expect(s,127,254,1.15f,12,0);
  expect(s,153,236,1.35f,8,0);
  for(float z:new float[]{1.6f,1.85f,2.1f,2.4f,2.7f,3,3.3f,3.6f,4})expect(s,168,224,z,0,0);
  int[] flat=new int[336*448];Arrays.fill(flat,0x434343);s.track(flat,4,0,0);ok(s.misses>0);
  expect(s,158,180,4,20,0);
  System.out.println(total+" passed");
 }
}
