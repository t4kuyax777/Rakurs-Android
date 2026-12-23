package photo.rakurs;
class Tracking{
 public static void main(String[] args){
  int[] a=new int[336*448],b=a.clone();
  for(int y=0;y<448;y++)for(int x=0;x<336;x++)a[y*336+x]=(int)(110+50*Math.cos(x/5.)+48*Math.sin(y/8.)+22*Math.cos((y+x)/4.))*65793;
  Shot q=new Shot(.42f,.6f,.37f,"");q.lock(a);
  for(int y=12;y<448;y++)for(int x=18;x<336;x++)b[y*336+x]=a[(y-12)*336+x-18];
  q.track(b);if(Math.abs(q.x*336-159)>1||Math.abs(q.y*448-281)>1)throw new AssertionError();
  q.track(new int[a.length]);if(q.misses==0)throw new AssertionError();
  Shot r=new Shot(0,1,.6f,"");if(r.x!=.3f||r.y!=.7f)throw new AssertionError();
  Shot.detail(a);int[] color=new int[a.length];for(int y=220;y<270;y++)for(int x=225;x<275;x++)color[y*336+x]=0xffab22;Shot hot=Shot.accent(color);if(hot==null||hot.x<.6||Shot.accent(new int[a.length])!=null)throw new AssertionError();System.out.println("6 passed");
 }
}
