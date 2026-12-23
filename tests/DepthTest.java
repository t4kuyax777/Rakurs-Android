package photo.rakurs;
class DepthTest {
    public static void main(String[] args){
        float[] map=new float[65536];
        Shot frame=new Shot(.5f,.5f,1,"");
        if(new Depth(map).score(frame,1,1,false)!=0)throw new AssertionError();
        for(int i=0;i<map.length;i++)
            map[i]=Math.abs(i%256-128)<64&&Math.abs(i/256-128)<64?10:1;
        if(new Depth(map).score(frame,1,1,false)<.35f)throw new AssertionError();
        for(int i=0;i<map.length;i++)map[i]=i/256;
        if(new Depth(map).score(frame,1,1,true)<.1f)throw new AssertionError();
        System.out.println("Depth tests passed");
    }
}
