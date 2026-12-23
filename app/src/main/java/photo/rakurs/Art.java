package photo.rakurs;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.*;
import android.view.*;
import java.util.*;
final class Art extends Drawable {
 String id; Main m; Paint p=new Paint(3); Bitmap thumb;
 static GradientDrawable pill(int color,int radius){
  GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;
 }
 Art(Main main,String icon){m=main;id=icon;p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);}
 static Art put(TextView v,Main m,String id,String label){
  v.setContentDescription(label);Art a=new Art(m,id);v.setBackground(a);return a;
 }
 void line(Canvas c,float... xy){for(int i=2;i<xy.length;i+=2)c.drawLine(xy[i-2],xy[i-1],xy[i],xy[i+1],p);}
 void fill(int col){p.setColor(col);p.setStyle(Paint.Style.FILL);}
 void stroke(int col,float size){p.setStyle(Paint.Style.STROKE);p.setColor(col);p.setStrokeWidth(size);}
 void spark(Canvas c,float x,float y,float a){
  Path h=new Path();h.moveTo(x,y-a);h.quadTo(x,y,x+a,y);h.quadTo(x,y,x,y+a);h.quadTo(x,y,x-a,y);h.quadTo(x,y,x,y-a);c.drawPath(h,p);
 }
 public void draw(Canvas c){
  Rect r=getBounds();c.save();c.translate(r.exactCenterX(),r.exactCenterY());float scale=m.getResources().getDisplayMetrics().density;c.scale(scale,scale);
  int w=Main.WHITE,g=Main.MINT;stroke(w,1.35f);
  switch(id){
   case "more":fill(w);for(int i=-1;i<=1;i++)c.drawCircle(i*6,0,1.6f,p);break;
   case "ratio":c.translate(-22,0);c.drawRoundRect(-5,-8,5,8,1,1,p);line(c,44,-2,47,1,50,-2);break;
   case "flash":int light=m.camera==null?0:m.camera.light;stroke(light==0?w:g,1.4f);
    line(c,2,-9,-6,1,0,1,-2,9,6,-1,0,-1,2,-9);if(light==0)line(c,-8,-9,8,9);break;
   case "iris":c.translate(-4,0);c.drawCircle(0,0,8,p);for(int i=0;i<6;i++){line(c,-2,-3.6f,7,-3.6f);c.rotate(60);}line(c,14,-1,17,2,20,-1);break;
   case "timer":stroke(m.delay>0?g:w,1.6f);c.drawArc(-7,-7,7,7,-90,310,false,p);line(c,0,-9,0,-6);line(c,0,0,-3,-3);break;
   case "auto":stroke(m.armed?g:w,1.5f);c.drawCircle(0,0,4,p);
    for(int i=0;i<4;i++){line(c,-8,-4,-8,-8,-4,-8);c.rotate(90);}break;
   case "switch":c.drawRoundRect(-8,-5,8,6,2,2,p);line(c,-4,-5,-2,-8,2,-8,4,-5);c.drawArc(-3,-3,3,3,15,295,false,p);line(c,2,-4,2,-1,-1,-1);break;
   case "album":
    if(thumb!=null){Path path=new Path();path.addRoundRect(-19,-19,19,19,5,5,Path.Direction.CW);c.clipPath(path);
     int a=Math.min(thumb.getWidth(),thumb.getHeight())/2,x=thumb.getWidth()/2,y=thumb.getHeight()/2;
     fill(w);c.drawBitmap(thumb,new Rect(x-a,y-a,x+a,y+a),new RectF(-19,-19,19,19),p);}
    stroke(0x99ffffff,1);c.drawRoundRect(-19,-19,19,19,5,5,p);
    if(thumb==null){line(c,-13,10,-4,0,2,6,6,2,13,10);c.drawCircle(7,-7,2,p);}break;
   case "magic":
    boolean cancel=(m.shot!=null||m.finding)&&!m.done;
    fill(cancel?0xff19181b:0xff251d00);c.drawCircle(0,0,22,p);
    if(cancel){stroke(w,1.8f);line(c,-4,-4,4,4);line(c,-4,4,4,-4);}
    else if(m.done){stroke(g,1.6f);c.drawArc(-6,-6,6,6,-90,335,false,p);line(c,-2,-9,1,-6,-2,-3);}
    else{fill(g);spark(c,0,3,7);spark(c,-6,-4,3.8f);spark(c,6,-6,4.6f);}break;
   case "undo":case "redo":if(id.equals("redo"))c.scale(-1,1);stroke(isEnabledColor(),1.5f);
    line(c,0,-7,-8,0,0,6,0,2);Path u=new Path();u.moveTo(0,2);u.quadTo(6,2,8,7);u.quadTo(8,-2,0,-3);u.lineTo(0,-7);c.drawPath(u,p);break;
  }c.restore();
 }
 int isEnabledColor(){return tint?Main.WHITE:0xff48464a;}boolean tint;
 public void setAlpha(int a){} public void setColorFilter(ColorFilter f){}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
