package photo.rakurs;
import java.util.*;
class Framing {
 public static void main(String[] args){
  int[] a=new int[336*448];Arrays.fill(a,0x444444);
  for(int j=130;j<204;j++)Arrays.fill(a,j*336+86,j*336+165,0xeb6634);
  List<Shot> regions=new ArrayList<>();Composition.accents(a,regions);
  if(regions.size()!=1)throw new AssertionError();
  Shot p=regions.get(0);if(Math.abs(p.x-.37)>.025||Math.abs(p.y-.37)>.025)throw new AssertionError();
  if(Composition.distance(p,p)!=0||Composition.distance(p,new Shot(.5f,.5f,1,""))<.2f)throw new AssertionError();
  for(float x:new float[]{0,.5f,1})for(float y:new float[]{0,.5f,1}){
   Shot q=new Shot(x,y,.10f,"");q.region=Scene.inspect(a,336,448,q,.75f,1);
   if(!Float.isFinite(Composition.structure(a,q,.75f,1)))throw new AssertionError();
  }
  System.out.println("12 passed");
 }
}
