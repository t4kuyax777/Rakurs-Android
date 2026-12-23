package photo.rakurs;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.graphics.*;
import android.view.*;
import android.media.*;
import android.util.*;
import android.os.*;
import java.util.*;
import java.nio.*;
import static android.hardware.camera2.CaptureRequest.*;
import static android.hardware.camera2.CameraCharacteristics.*;
@SuppressWarnings("deprecation")
class Lens extends CameraDevice.StateCallback {
 final Main m;CameraCharacteristics info;CameraDevice device;CameraCaptureSession session;Surface surface;ImageReader jpeg,raw;
 boolean closed,manual,flash,front;int angle,ev,iso,light;long nanos;float z=1,min=1,max=1;Rect sensor;Range<Float> zoom;
 MeteringRectangle[] area;Image negative;TotalCaptureResult meta;
 Lens(Main main){m=main;front=m.front;}
 Size choose(Size[] list,int goal){
  Size best=null;double cost=1e10;
  for(Size s:list){int w=s.getWidth(),h=s.getHeight();double v=Math.abs(w/(double)h-4./3)*55+Math.abs(Math.log((double)w*h/goal));
   if(v<cost){best=s;cost=v;}}
  return best;
 }
 void start()throws Exception{
  CameraManager mgr=m.getSystemService(CameraManager.class);
  for(String id:mgr.getCameraIdList()){
   info=mgr.getCameraCharacteristics(id);
   if(info.get(LENS_FACING)!=(front?LENS_FACING_FRONT:LENS_FACING_BACK))continue;
   sensor=info.get(SENSOR_INFO_ACTIVE_ARRAY_SIZE);angle=info.get(SENSOR_ORIENTATION);
   flash=Boolean.TRUE.equals(info.get(FLASH_INFO_AVAILABLE));
   for(int a:info.get(REQUEST_AVAILABLE_CAPABILITIES))if(a==REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)manual=true;
   if(Build.VERSION.SDK_INT>=30)zoom=info.get(CONTROL_ZOOM_RATIO_RANGE);
   if(zoom!=null){min=zoom.getLower();max=zoom.getUpper();}else max=info.get(SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
   mgr.openCamera(id,this,m.ui);return;
  }throw new Exception();
 }
 public void onError(CameraDevice d,int code){d.close();fail();}
 public void onDisconnected(CameraDevice d){d.close();fail();}
 void fail(){if(!closed){m.release();m.status="Коснитесь для перезапуска";m.overlay.invalidate();}}
 public void onOpened(CameraDevice d){
  if(closed){d.close();return;}device=d;
  try{
   StreamConfigurationMap map=info.get(SCALER_STREAM_CONFIGURATION_MAP);
   Size a=choose(map.getOutputSizes(SurfaceTexture.class),1000000),b=choose(map.getOutputSizes(ImageFormat.JPEG),m.high?48000000:12000000);
   SurfaceTexture t=m.preview.getSurfaceTexture();t.setDefaultBufferSize(a.getWidth(),a.getHeight());surface=new Surface(t);
   Matrix tx=new Matrix();float x=m.preview.getWidth()/2f,y=m.preview.getHeight()/2f;
   if(angle==270)tx.postRotate(180,x,y);
   if(front)tx.postScale(-1,1,x,y);m.preview.setTransform(tx);
   jpeg=ImageReader.newInstance(b.getWidth(),b.getHeight(),ImageFormat.JPEG,2);
   jpeg.setOnImageAvailableListener(r->{
    if(closed)return;
    try(Image img=r.acquireNextImage()){
     if(img==null)return;ByteBuffer buf=img.getPlanes()[0].getBuffer();byte[] bytes=new byte[buf.remaining()];buf.get(bytes);m.received(bytes,front);
    }catch(Exception e){m.timeout.run();}
   },m.ui);
   ArrayList<Surface> outputs=new ArrayList<>(Arrays.asList(surface,jpeg.getSurface()));
   if(m.dng){
    Size[] choices=map.getOutputSizes(ImageFormat.RAW_SENSOR);
    if(choices!=null&&choices.length>0){
     Size s=choose(choices,12000000);raw=ImageReader.newInstance(s.getWidth(),s.getHeight(),ImageFormat.RAW_SENSOR,2);
     raw.setOnImageAvailableListener(r->{if(!closed){negative=r.acquireNextImage();pair();}},m.ui);outputs.add(raw.getSurface());
    }else{m.dng=false;m.say("Камера не выдаёт RAW");}
   }
   d.createCaptureSession(outputs,new CameraCaptureSession.StateCallback(){
    public void onConfigured(CameraCaptureSession s){if(closed){s.close();return;}session=s;repeat();m.started();}
    public void onConfigureFailed(CameraCaptureSession s){if(closed)return;if(raw!=null||m.high){m.say("Возврат к штатному JPEG");m.high=m.dng=false;m.release();m.open();}else fail();}
   },m.ui);
  }catch(Exception e){fail();}
 }
 void pair(){
  if(negative==null||meta==null)return;
  Image image=negative;negative=null;TotalCaptureResult result=meta;meta=null;
  m.worker.execute(()->{try(Image img=image;DngCreator dc=new DngCreator(info,result)){
   dc.setOrientation(angle==90?6:8);m.write("dng",os->dc.writeImage(os,img));
  }catch(Exception e){m.ui.post(()->m.say("RAW не сохранён"));}});
 }
 Rect crop(){int w=(int)(sensor.width()/Math.max(1,z)/2),h=(int)(sensor.height()/Math.max(1,z)/2);
  return new Rect(sensor.centerX()-w,sensor.centerY()-h,sensor.centerX()+w,sensor.centerY()+h);}
 void focus(float x,float y){
  if(front)x=1-x;
  Rect r=zoom==null?crop():sensor;
  int u=(int)(r.left+r.width()*(angle==90?y:1-y)),v=(int)(r.top+r.height()*(angle==90?1-x:x));
  Rect box=new Rect(u-r.width()/16,v-r.height()/16,u+r.width()/16,v+r.height()/16);box.intersect(r);
  area=new MeteringRectangle[]{new MeteringRectangle(box,950)};
  try{session.capture(request(false,true),null,m.ui);repeat();}catch(Exception ignored){}
  MeteringRectangle[] prev=area;m.ui.postDelayed(()->{if(!closed&&area==prev){area=null;repeat();}},2500);
 }
 CaptureRequest request(boolean still,boolean trigger)throws Exception{
  CaptureRequest.Builder b=device.createCaptureRequest(still?CameraDevice.TEMPLATE_STILL_CAPTURE:CameraDevice.TEMPLATE_PREVIEW);
  b.addTarget(still?jpeg.getSurface():surface);if(still&&raw!=null)b.addTarget(raw.getSurface());
  if(zoom!=null)b.set(CONTROL_ZOOM_RATIO,z);else b.set(SCALER_CROP_REGION,crop());
  if(iso>0&&manual){
   b.set(CONTROL_AE_MODE,CONTROL_AE_MODE_OFF);b.set(SENSOR_SENSITIVITY,info.get(SENSOR_INFO_SENSITIVITY_RANGE).clamp(iso));
   b.set(SENSOR_EXPOSURE_TIME,info.get(SENSOR_INFO_EXPOSURE_TIME_RANGE).clamp(nanos));
  }else{
   b.set(CONTROL_AE_EXPOSURE_COMPENSATION,info.get(CONTROL_AE_COMPENSATION_RANGE).clamp(ev));
   if(flash&&light==1)b.set(CONTROL_AE_MODE,CONTROL_AE_MODE_ON_AUTO_FLASH);
  }
  if(flash&&light==2)b.set(FLASH_MODE,FLASH_MODE_TORCH);
  if(area!=null){
   if(info.get(CONTROL_MAX_REGIONS_AF)>0)b.set(CONTROL_AF_REGIONS,area);
   if(info.get(CONTROL_MAX_REGIONS_AE)>0)b.set(CONTROL_AE_REGIONS,area);
   if(info.get(CONTROL_MAX_REGIONS_AF)>0){b.set(CONTROL_AF_MODE,CONTROL_AF_MODE_AUTO);if(trigger)b.set(CONTROL_AF_TRIGGER,CONTROL_AF_TRIGGER_START);}
  }
  if(still){b.set(JPEG_ORIENTATION,angle);b.set(JPEG_QUALITY,(byte)97);}
  return b.build();
 }
 void repeat(){if(session!=null&&!closed)try{session.setRepeatingRequest(request(false,false),null,m.ui);}catch(Exception e){m.say("Параметры камеры недоступны");}}
 void snap()throws Exception{
  session.capture(request(true,false),new CameraCaptureSession.CaptureCallback(){
   public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest req,TotalCaptureResult res){if(!closed&&raw!=null){meta=res;pair();}}
   public void onCaptureFailed(CameraCaptureSession s,CaptureRequest req,CaptureFailure f){if(!closed)m.timeout.run();}
  },m.ui);
 }
 void close(){closed=true;if(session!=null)session.close();if(device!=null)device.close();if(negative!=null)negative.close();if(raw!=null)raw.close();if(jpeg!=null)jpeg.close();if(surface!=null)surface.release();}
}
