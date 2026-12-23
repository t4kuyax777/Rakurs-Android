package photo.rakurs;
import java.util.Arrays;
class Offline {
 static int n;
 static void expect(boolean v){if(!v)throw new AssertionError("case "+n);n++;}
 public static void main(String[] args){
  expect(Scene.zoom(.5f,.22f,8)==2.3f);
  expect(Scene.zoom(1,.21f,4)==4);
  expect(Scene.zoom(1,.21f,2)==2);
  expect(Scene.zoom(1,.1f,5)==5);
  expect(Scene.zoom(1,.5f,6)==2);
  expect(Scene.zoom(1,.6f,8)==1.7f);
  expect(Scene.zoom(1,.5f,1.3f)==1.3f);
  expect(Scene.zoom(4,.25f,4)==4);
  expect(Scene.zoom(4,.25f,5)==5);
  expect(Scene.zoom(4,.25f,2)==4);
  int[] a=new int[336*448],b=a.clone();Arrays.fill(b,0xffffffff);
  Shot frame=new Shot(.5f,.5f,1,"");
  expect(Scene.inspect(a,336,448,frame).ev()>0);
  expect(Scene.inspect(b,336,448,frame).ev()<0);
  expect(Scene.difference(a,b)==255);
  expect(Scene.difference(a,a)==0);
  Arrays.fill(a,0xff206214);
  expect(Scene.inspect(a,336,448,frame).green>.99f);
  Arrays.fill(a,0xfff09010);
  expect(Scene.inspect(a,336,448,frame).grade()[13]==8);
  for(float x:new float[]{0,.5f,1})for(float y:new float[]{0,.5f,1})expect(Float.isFinite(Scene.inspect(a,336,448,new Shot(x,y,.22f,"")).bias()));
  System.out.println(n+" passed");
 }
}
