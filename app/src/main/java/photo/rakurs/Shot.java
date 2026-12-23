package photo.rakurs;
final class Shot {
    Scene region;float focusX=.5f,focusY=.5f;float x,y,size,value; String title; volatile int misses; Tracker tracker; float magnification=1;
    static float clip(float x,float min,float max){return Math.max(min,Math.min(x,max));}
    Shot(float u,float v,float s,String name){
        size=clip(s,.1f,1);x=clip(u,size/2,1-size/2);y=clip(v,size/2,1-size/2);title=name;
    }
    static int light(int c){return ((c>>16&255)*3+(c>>8&255)*6+(c&255))/10;}
    static Shot detail(int[] p){
        double max=-1;Shot best=null;
        for(int y=112;y<=336;y+=56)for(int x=84;x<=252;x+=42){
            double sum=0;
            for(int j=y-96;j<y+96;j+=4)for(int i=x-72;i<x+72;i+=4){
                int k=j*336+i,c=p[k];int a=light(c);
                sum+=Math.min(100,Math.abs(a-light(p[k+3]))+Math.abs(a-light(p[k+1008])))+.15*Math.abs((c>>16&255)-(c&255));
            }
            if(sum>max){max=sum;best=new Shot(x/336f,y/448f,.5f,"Свет и детали");}
        }
        best.value=.12f;return best;
    }
    void lock(int[] p){tracker=new Tracker(p,x,y,size);}
    void track(int[] p){track(p,1,0,0);}
    void track(int[] p,float zoom,float panX,float panY){
        if(tracker==null){lock(p);return;}
        if(tracker.update(p,zoom,panX,panY)){
            x=tracker.x/336;y=tracker.y/448;magnification=tracker.scale;
        }
        misses=tracker.lost;
    }
    static Shot accent(int[] p){
        double[] count=new double[3],sx=new double[3],sy=new double[3];
        for(int y=2;y<446;y+=2)for(int x=2;x<334;x+=2){
            int c=p[y*336+x],r=c>>16&255,g=c>>8&255,b=c&255;
            int k=r>226&&g>122&&r-b>94?0:r-b>51&&r-g>32&&r>115?1:g-r>11&&g-b>15&&g>42?2:-1;
            if(k<0)continue;
            double v=1-Math.abs(x-168)/420.-Math.abs(y-224)/550.;
            count[k]+=v;sx[k]+=v*x;sy[k]+=v*y;
        }
        Shot best=null;
        for(int k=0;k<3;k++){
            double mass=count[k]/25000;
            if(mass<.004||mass>.27)continue;
            float size=clip((float)Math.sqrt(mass)*1.8f+.17f,.32f,.74f);
            Shot q=new Shot((float)(sx[k]/count[k]/336),(float)(sy[k]/count[k]/448)-(k==0?.08f:0),size,new String[]{"Золотой свет","Тёплый акцент","Оттенки зелени"}[k]);
            q.value=k==0?.52f:.32f+(float)Math.min(.15,mass);
            if(best==null||q.value>best.value)best=q;
        }return best;
    }
}
