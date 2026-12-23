package photo.rakurs;
import java.util.Arrays;

final class Depth {
    private final float[] map;
    private final float low,span;
    Depth(float[] values){
        map=values;
        float[] sample=new float[4096];
        for(int i=0;i<4096;i++)sample[i]=values[(i/64*4+2)*256+i%64*4+2];
        Arrays.sort(sample);
        low=sample[205];span=sample[3890]-low;
    }
    boolean valid(){return Float.isFinite(span)&&span>Math.max(.0001f,.04f*Math.abs(low));}
    float at(float x,float y){
        int i=(int)Shot.clip(x*256,0,255)+(int)Shot.clip(y*256,0,255)*256;
        return Shot.clip((map[i]-low)/span,0,1);
    }
    float score(Shot q,float dx,float dy,boolean wide){
        if(!valid())return 0;
        float center=0,rim=0,top=0,bottom=0;
        for(int j=0;j<12;j++)for(int i=0;i<12;i++){
            float u=(i-5.5f)/12,v=(j-5.5f)/12;
            float z=at(q.x+u*q.size*dx,q.y+v*q.size*dy);
            if(i>=3&&i<9&&j>=3&&j<9)center+=z;
            if(i<2||i>=10||j<2||j>=10)rim+=z;
            if(j<4)top+=z;
            if(j>=8)bottom+=z;
        }
        float separation=center/36-rim/80;
        float layers=Math.max(0,(bottom-top)/48);
        return wide?.24f*layers:.42f*separation+.06f*layers;
    }
}
