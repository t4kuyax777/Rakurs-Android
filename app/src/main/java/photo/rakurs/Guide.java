package photo.rakurs;

class Guide {
    static class Sample {
        float x=.5f,y=.5f,light;
        boolean found;
    }
    // Estimate the location of visual detail using local luminance gradients.
    static Sample measure(int[] rgb,int w,int h) {
        Sample s=new Sample();
        int[] l=new int[rgb.length];
        for(int i=0;i<rgb.length;i++){
            int c=rgb[i];
            l[i]=(((c>>16)&255)*3+((c>>8)&255)*6+(c&255))/10;
            s.light+=l[i];
        }
        s.light/=l.length;
        double total=0,xsum=0,ysum=0;
        for(int y=2;y<h-2;y+=2) for(int x=2;x<w-2;x+=2){
            int i=y*w+x;
            double v=Math.max(0,Math.abs(l[i-2]-l[i+2])+Math.abs(l[i-2*w]-l[i+2*w])-34);
            v*=v;
            total+=v; xsum+=v*x; ysum+=v*y;
        }
        if(total>30.0*w*h){
            s.found=true; s.x=(float)(xsum/total/w); s.y=(float)(ysum/total/h);
        }
        return s;
    }
}
