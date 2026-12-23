package photo.rakurs;

import android.app.*;
import android.content.*;
import android.graphics.*;

import android.hardware.*;

import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.io.*;
import java.util.Locale;

@SuppressWarnings("deprecation")
public class Main extends Activity implements SensorEventListener, TextureView.SurfaceTextureListener {
    static final int MINT=0xffffd600, DARK=0xff000000, WHITE=0xfffafaf6;
    Vision vision;
    int shootingMode,zoomLimit;
    float ceiling(){return camera==null?zoomLimit:Math.min(camera.max,zoomLimit);}
    void zoomMenu(){
        String[] limits={"2×   Мягкое приближение","3×   Сбалансированное","4×   Крупный план","5×   Мелкие детали"};
        new AlertDialog.Builder(this).setTitle("Предел автозума").setSingleChoiceItems(limits,zoomLimit-2,(d,i)->{
            d.dismiss();arm(false);reset();zoomLimit=i+2;getPreferences(0).edit().putInt("limit",zoomLimit).apply();
            if(factor>=ceiling())setZoom(1);say("Предел автозума до "+zoomLimit+"×");
        }).show();
    }
    boolean compare,watch,manualEV,choosing,pinned,automaticCountdown;
    long gyroStamp,pressed;
    float panX,panY;
    float error(){return shot==null?0:Math.max(Math.abs(shot.x-.5f),Math.abs(shot.y-.5f));}
    void learn(Shot q,Shot[] set){
        if(set.length<2)return;
        SharedPreferences pref=getPreferences(0);
        float meanSize=0,meanOffset=0;
        for(Shot a:set){meanSize+=a.size;meanOffset+=Math.hypot(a.x-.5,a.y-.5);}
        float close=Shot.clip(pref.getFloat("close",0)*.92f+(meanSize/set.length-q.size)*.9f,-1,1);
        float side=Shot.clip(pref.getFloat("side",0)*.92f+((float)Math.hypot(q.x-.5,q.y-.5)-meanOffset/set.length)*1.5f,-1,1);
        pref.edit().putFloat("close",close).putFloat("side",side).apply();
    }
    long nextWatch;
    int[] previousFrame,watchedFrame;
    float movement;
    Scene metrics;
    String[] modesList={"Авто","Пейзаж","Объект"};
    TextView autoButton,flash,hint;
    LinearLayout zoomBar;
    Art cover;
    boolean armed;
    long readySince;
    float previousX,previousY;
    TextureView preview;
    FrameLayout finder;
    Overlay overlay;
    TextView timer,album,shutter;
    Lens camera;boolean dng,high,editing,dragging,adjusting,zooming;
    Shot shot;boolean finding;TextView magic,ratio;int format;float[] ratios={.75f,.8f,1,.5625f};
    String[] formats={"3:4","4:5","1:1","9:16"};
    float downX,downY,goal,base,offsetX,offsetY;int steady;boolean done;
    float dx(){return Math.min(1,ratios[format]/.75f);}
    float dy(){return Math.min(1,.75f/ratios[format]);}
    Studio studio;
    SensorManager sensors;
    Handler ui=new Handler(Looper.getMainLooper());
    ExecutorService worker=Executors.newSingleThreadExecutor();
    boolean active,front,lines=true,busy,analyzing,shooting;
    int delay,seconds,epoch;
    float tilt,factor=1;float paintX=-1,paintY;
    boolean canZoom;
    Uri last;
    String status="Запуск камеры…";
    Guide.Sample sample;
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    TextView button(LinearLayout row,String name,int size,Runnable action){
        TextView b=new TextView(this);
        b.setText(name); b.setTextSize(size); b.setTextColor(WHITE);
        b.setAutoSizeTextTypeUniformWithConfiguration(10,size,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        b.setGravity(Gravity.CENTER); b.setSingleLine();
        b.setBackgroundResource(android.R.drawable.list_selector_background);
        b.setOnClickListener(v->{if(!busy && !shooting && seconds==0) action.run();});
        row.addView(b,new LinearLayout.LayoutParams(0,-1,1));
        return b;
    }
    LinearLayout row(LinearLayout root,int h){
        LinearLayout l=new LinearLayout(this);
        root.addView(l,-1,dp(h)); return l;
    }
    public void onCreate(Bundle b){
        super.onCreate(b);studio=new Studio(this);vision=new Vision(getAssets());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setGravity(Gravity.CENTER_VERTICAL);root.setBackgroundColor(DARK);
        root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()); return i;
        });
        setContentView(root);
        getWindow().setStatusBarColor(DARK);getWindow().setNavigationBarColor(DARK);
        zoomLimit=getPreferences(0).getInt("limit",4);watch=getPreferences(0).getBoolean("watch",false);shootingMode=getPreferences(0).getInt("mode",0);
        LinearLayout top=row(root,44);top.setPadding(dp(13),0,dp(9),0);
        ratio=button(top,"  "+formats[0],13,()->new AlertDialog.Builder(this).setTitle("Формат кадра").setItems(formats,(a,i)->{format=i;ratio.setText("  "+formats[i]);arm(false);reset();}).show());
        fixed(ratio,78);Art.put(ratio,this,"ratio","Формат кадра");
        top.addView(new View(this),new LinearLayout.LayoutParams(0,-1,1));
        flash=icon(top,"flash","Вспышка",this::lightMenu,42);
        icon(top,"iris","Выбор сюжета",this::sceneMenu,47);
        icon(top,"more","Настройки",this::menu,42);
        FrameLayout space=new FrameLayout(this);
        root.addView(space,new LinearLayout.LayoutParams(-1,0,1));
        root.addOnLayoutChangeListener((v,l,t,r,bot,ol,ot,orr,ob)->{
            int free=bot-t-v.getPaddingTop()-v.getPaddingBottom()-dp(204);
            int h=Math.min((r-l-v.getPaddingLeft()-v.getPaddingRight())*4/3,free);
            if(h>0&&space.getLayoutParams().height!=h)space.setLayoutParams(new LinearLayout.LayoutParams(-1,h));
        });
        finder=new FrameLayout(this);
        space.addView(finder,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        space.addOnLayoutChangeListener((v,l,t,r,bot,ol,ot,or,ob)->{
            int w=Math.min(r-l,(bot-t)*3/4);
            if(w>0 && (finder.getLayoutParams().width!=w||finder.getLayoutParams().height!=w*4/3))
                finder.setLayoutParams(new FrameLayout.LayoutParams(w,w*4/3,Gravity.CENTER));
        });
        preview=new TextureView(this); finder.addView(preview);
        preview.setSurfaceTextureListener(this);
        overlay=new Overlay(); finder.addView(overlay);
        overlay.setOnTouchListener(this::touch);
        zoomBar=new LinearLayout(this);zoomBar.setGravity(17);
        FrameLayout.LayoutParams zp=new FrameLayout.LayoutParams(-2,dp(44),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        zp.bottomMargin=dp(12);finder.addView(zoomBar,zp);
        hint=new TextView(this);hint.setGravity(17);hint.setTextColor(0xffaaaaae);hint.setTextSize(12);hint.setSingleLine();
        hint.setAutoSizeTextTypeUniformWithConfiguration(10,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        hint.setPadding(dp(10),0,dp(10),0);root.addView(hint,-1,dp(28));
        LinearLayout tools=row(root,38);tools.setGravity(17);
        timer=icon(tools,"timer","Таймер",()->{
            delay=delay==0?3:delay==3?10:0;timer.invalidate();say(delay==0?"Таймер выключен":delay+" с");
        },54);
        autoButton=icon(tools,"auto","Автоматический спуск",()->{arm(!armed);if(armed){if(shot==null&&!finding)find();say("Снимок после 1,5 с покоя");}else say("Автоспуск выключен");},54);
        LinearLayout actions=row(root,94);actions.setPadding(dp(17),0,dp(17),dp(10));
        album=button(actions,"",14,()->{if(!busy)studio.album();});
        cover=Art.put(album,this,"album","Альбом");thumbnail();
        shutter=button(actions,"",16,this::begin);
        shutter.setContentDescription("Снять фото");
        shutter.setBackground(new android.graphics.drawable.Drawable(){
            Paint p=new Paint(1);
            public void draw(Canvas c){
                int x=getBounds().centerX(),y=getBounds().centerY();
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(WHITE);
                c.drawCircle(x,y,dp(30),p);p.setStyle(Paint.Style.FILL);p.setColor(busy||shutter.isSelected()?MINT:WHITE);
                c.drawCircle(x,y,dp(26),p);
            }
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
            public void setAlpha(int a){}
            public void setColorFilter(ColorFilter f){}
        });
        magic=button(actions,"",17,this::find);Art.put(magic,this,"magic","Найти кадр");
        magic.setOnLongClickListener(v->{
            if(camera==null||camera.session==null||busy||seconds>0||zooming)return true;
            arm(false);if(done)setZoom(base);reset();find();compare=finding;return true;
        });
        album.setOnLongClickListener(v->{showLast();return true;});
        sensors=(SensorManager)getSystemService(SENSOR_SERVICE);
        String uri=getPreferences(0).getString("photo",null);
        if(uri!=null)last=Uri.parse(uri);
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0)
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},7);
    }
    void fixed(View v,int width){v.setLayoutParams(new LinearLayout.LayoutParams(dp(width),-1));}
    TextView icon(LinearLayout row,String id,String name,Runnable action,int width){
        TextView t=button(row,"",12,action);fixed(t,width);Art.put(t,this,id,name);return t;
    }
    void thumbnail(){
        worker.execute(()->{
            File[] files=studio.dir.listFiles();android.graphics.Bitmap img=null;
            if(files!=null&&files.length>0)try{img=studio.read(java.util.Collections.max(java.util.Arrays.asList(files)),140);}catch(Exception ignored){}
            Bitmap picture=img;ui.post(()->{cover.thumb=picture;album.invalidate();});
        });
    }
    void sceneMenu(){
        new AlertDialog.Builder(this).setTitle("Сюжет").setSingleChoiceItems(modesList,shootingMode,(dlg,i)->{
            dlg.dismiss();arm(false);reset();shootingMode=i;getPreferences(0).edit().putInt("mode",i).apply();
            if(camera!=null)setZoom(i==1?camera.min:1);say(modesList[i]);
        }).show();
    }
    void lightMenu(){
        Lens l=camera;if(l==null||!l.flash){say("Вспышка недоступна");return;}
        new AlertDialog.Builder(this).setTitle("Вспышка").setSingleChoiceItems(new String[]{"Выключена","Авто","Фонарь"},l.light,(a,k)->{
            a.dismiss();l.light=k;if(k==1)l.iso=0;l.repeat();flash.invalidate();
        }).show();
    }
    void zoomButtons(){
        zoomBar.removeAllViews();Lens lens=camera;if(lens==null)return;
        float[] steps={lens.min,1,2,3,4,8};float last=-1,nearest=lens.min;
        for(float z:steps)if(z>=lens.min&&z<=lens.max&&Math.abs(z-factor)<Math.abs(nearest-factor))nearest=z;
        for(float z:steps){
            if(z<lens.min||z>lens.max||z<=last+.02f)continue;last=z;
            boolean selected=z==nearest;float shown=selected?factor:z;
            String name=String.format(new Locale("ru"),"%.1f",shown).replace(",0","")+"×";
            TextView t=button(zoomBar,name,12,()->{arm(false);reset();setZoom(z);});
            t.setTextColor(selected?MINT:WHITE);t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setBackground(Art.pill(selected?0xb0403100:0x85060506,dp(22)));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(37),dp(37));lp.setMargins(dp(1),0,dp(1),0);t.setLayoutParams(lp);
        }
        icon(zoomBar,"switch","Сменить камеру",this::switchLens,40);
    }
    void arm(boolean enabled){
        armed=enabled;readySince=0;
        autoButton.invalidate();
    }
    void switchLens(){if(busy)return;release();front=!front;open();}
    void menu(){
        arm(false);
        new AlertDialog.Builder(this).setTitle("Ракурс  6.0").setItems(new String[]{lines?"Скрыть сетку":"Показать сетку","Экспозиция","Выдержка и ISO",dng?"RAW + JPEG ✓":"RAW + JPEG",high?"Макс. размер ✓":"Макс. размер","Импортировать фото","Инструкция",watch?"Выключить постоянный поиск":"Включить постоянный поиск","Предел автозума   "+zoomLimit+"×","Сбросить предпочтения кадра","Модели и анализ"},(d,i)->{
            Lens l=camera;
            if(i==10){
                new AlertDialog.Builder(this).setTitle("Последний анализ").setMessage(vision.ai.status+
                    "\n\nВ режиме «Авто» тип сцены помогает выбрать масштаб. Карта глубины показывает, что ближе, а что дальше. Расстояние в метрах не измеряется.\n\nВсё работает на телефоне.").setPositiveButton("Закрыть",null).show();return;
            }
            if(i==9){getPreferences(0).edit().remove("close").remove("side").apply();say("Предпочтения сброшены");return;}if(i==8){zoomMenu();return;}if(i==7){watch=!watch;getPreferences(0).edit().putBoolean("watch",watch).apply();reset();return;}if(i==6){help();return;}if(i==5){studio.pick();return;}if(l==null||l.session==null)return;
            if(i==0){lines=!lines;overlay.invalidate();}
            if(i==1)exposure();
            if(i==2){if(!l.manual){say("Ручной режим недоступен");return;}
                new AlertDialog.Builder(this).setItems(new String[]{"Авто","ISO 100","ISO 200","ISO 400","ISO 800","ISO 1600","ISO 3200"},(a,k)->{
                    if(k==0){l.iso=0;l.repeat();return;}
                    new AlertDialog.Builder(this).setItems(new String[]{"1/1000","1/500","1/250","1/125","1/60","1/30","1/15","1/4","1 с"},(b,j)->{
                        l.iso=100<<(k-1);l.nanos=1000000000L/new int[]{1000,500,250,125,60,30,15,4,1}[j];l.repeat();say("Ручная экспозиция");
                    }).show();}).show();}
            if(i==3||i==4){if(i==3)dng=!dng;else high=!high;release();open();}
        }).show();
    }
    void setEv(float v){
        Lens l=camera;if(l==null||l.session==null||l.iso!=0)return;
        float unit=l.info.get(android.hardware.camera2.CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP).floatValue();
        if(!(unit>0))return;
        l.ev=l.info.get(android.hardware.camera2.CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE).clamp(Math.round(v/unit));
        l.repeat();
    }
    void exposure(){
        new AlertDialog.Builder(this).setItems(new String[]{"−2 EV","−1 EV","−0,5 EV","0 EV","+0,5 EV","+1 EV","+2 EV"},(d,i)->{
            if(camera!=null){camera.iso=0;manualEV=i!=3;setEv(new float[]{-2,-1,-.5f,0,.5f,1,2}[i]);}
        }).show();
    }
    void find(){
        if(camera==null||camera.session==null)return;
        if(factor>=ceiling()&&shot==null){say("Уменьшите зум или измените предел в меню");arm(false);return;}
        if(shot!=null||finding){boolean again=done;reset();if(!again){arm(false);return;}setZoom(base);}
        reset();finding=true;base=factor;magic.setContentDescription("Отменить поиск");magic.invalidate();
    }
    boolean touch(View v,MotionEvent e){
        if(busy||seconds>0)return true;
        float x=e.getX()/v.getWidth(),y=e.getY()/v.getHeight();
        if(e.getActionMasked()==0){
            pressed=SystemClock.elapsedRealtime();downX=x;downY=y;dragging=false;adjusting=shot!=null&&!done&&Math.abs(x-shot.x)<shot.size*.4&&Math.abs(y-shot.y)<shot.size*.4;
            if(adjusting){offsetX=x-shot.x;offsetY=y-shot.y;}
        }else if(e.getActionMasked()==2&&camera!=null&&camera.session!=null){
            if(!dragging&&Math.hypot(x-downX,y-downY)<.025)return true;
            if(!dragging){Shot old=shot;reset();pinned=true;shot=old;dragging=true;base=factor;}
            if(adjusting&&shot!=null)shot=new Shot(x-offsetX,y-offsetY,shot.size,"Мой кадр");
            else shot=new Shot((x+downX)/2,(y+downY)/2,Math.max(Math.abs(x-downX)/dx(),Math.abs(y-downY)/dy()),"Мой кадр");
            magic.setContentDescription("Отменить поиск");magic.invalidate();overlay.invalidate();
        }else if(e.getActionMasked()==1||e.getActionMasked()==3){
            if(!dragging&&e.getActionMasked()==1){
                if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0)settings();else if(camera==null)open();else {
                    if(camera.session!=null&&SystemClock.elapsedRealtime()-pressed>=400){
                        arm(false);reset();pinned=true;base=factor;
                        shot=new Shot(x,y,Math.max(.26f,base/ceiling()),"Моя цель");
                        shot.x=Shot.clip(x,.06f,.94f);shot.y=Shot.clip(y,.06f,.94f);
                        magic.setContentDescription("Снять фиксацию");magic.invalidate();overlay.invalidate();
                        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    }
                    camera.focus(x,y);
                }
            }
            dragging=false;
        }return true;
    }
    float tolerance(){return shot==null?.045f:done?.072f:Math.max(.021f,shot.size*.085f);}
    String advice(){
        if(finding)return "Ищу композицию…";
        if(shot!=null){
            if(shot.misses>0)return shot.misses<5?"Ищу прежнюю цель…":"Верните объект в кадр";
            if(zooming)return "Приближаю…";
            if(!done||error()>tolerance()){
                float x=shot.x-.5f,y=shot.y-.5f;
                if(Math.max(Math.abs(x),Math.abs(y))>tolerance())return shot.title+"   "+(Math.abs(x)>Math.abs(y)?x>0?"Вправо →":"← Влево":y>0?"↓ Ниже":"↑ Выше");
                return shot.title+" · не двигайтесь";
            }
            if(Math.abs(tilt)>4)return "Выровняйте горизонт";
            if(metrics!=null&&metrics.light<12)return "Слишком темно · добавьте свет";
            if(metrics!=null&&metrics.white>.45f)return "Слишком ярко · уменьшите экспозицию";
            if(metrics!=null&&metrics.edges<1.4f)return "Проверьте фокус и детали";
            if(sample==null||steady<2||movement>12)return "Удерживайте телефон";
            return "Можно снимать";
        }
        return camera==null?status:watch&&factor<ceiling()?"Поиск включён · задержите камеру":"Нажмите ✦ для поиска композиции";
    }
    void autoCheck(){
        if(sample==null||!armed||busy||seconds>0||!active||!hasWindowFocus()||!advice().equals("Можно снимать")){
            readySince=0;return;
        }
        long now=SystemClock.elapsedRealtime();
        if(readySince==0||Math.hypot(previousX-sample.x,previousY-sample.y)>.035){
            readySince=now;previousX=sample.x;previousY=sample.y;
        }else if(now-readySince>=1500){automaticCountdown=true;begin();}
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==84&&result==RESULT_OK&&data!=null&&data.getData()!=null){studio.importPhoto(data.getData());return;}
    }
    void help(){
        arm(false);
        new AlertDialog.Builder(this).setTitle("Ракурс  6.0").setMessage(
        "Короткое нажатие ✦ выбирает кадр. Удерживайте ✦ для просмотра до трёх вариантов с обработкой. В меню можно включить постоянный поиск. Предел автозума выбирается в меню от 2× до 5×. Высокий цифровой зум снижает детализацию. Поверните телефон по стрелке и удерживайте его для зума. Можно обвести участок пальцем, сдвинуть рамку за середину или начертить заново. Касание задаёт фокус. Удерживайте палец на предмете полсекунды, чтобы закрепить цель. Выбор из нескольких кадров уточняет предпочтения. Сброс доступен в меню. Значок справа от зума меняет камеру.\n\nАвто делает один снимок при стабильной готовности. Для включения нажмите прицел рядом с таймером. При ручном спуске нажмите белый круг.\n\nНажмите диафрагму вверху для выбора сюжета. «Пейзаж» сохраняет широкий план, «Объект» ищет детали, «Авто» сравнивает оба варианта.\n\nАльбом хранит оригиналы в приложении. Сохраните копию в галерею перед удалением приложения. Удерживайте «Сохранить» для отправки или сброса правок. RAW записывается сразу в Pictures/Rakurs.")
        .setPositiveButton("Понятно",null).show();
    }
    void reset(){panX=panY=0;pinned=false;compare=choosing=false;nextWatch=SystemClock.elapsedRealtime()+2100;watchedFrame=previousFrame=null;paintX=-1;ui.removeCallbacks(ramp);shot=null;steady=0;finding=done=zooming=dragging=false;magic.setContentDescription("Найти кадр");magic.invalidate();readySince=0;epoch++;sample=null;status="Оцениваю кадр…";overlay.invalidate();}
    public void onResume(){
        super.onResume();active=true;gyroStamp=0;
        Sensor gyro=sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        if(gyro!=null)sensors.registerListener(this,gyro,SensorManager.SENSOR_DELAY_GAME);
        sensors.registerListener(this,sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER),SensorManager.SENSOR_DELAY_UI);
        if(checkSelfPermission(android.Manifest.permission.CAMERA)==0)open();
        else {status="Нужен доступ к камере";overlay.invalidate();}
    }
    public void onPause(){active=false;arm(false);sensors.unregisterListener(this);release();super.onPause();}
    public void onDestroy(){worker.execute(vision::close);worker.shutdown();super.onDestroy();}
    public void onRequestPermissionsResult(int req,String[] p,int[] results){
        super.onRequestPermissionsResult(req,p,results);
        if(results.length>0 && results[0]==0)open();
        else {status="Разрешите камеру в настройках";overlay.invalidate();}
    }
    public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){open();}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture t){release();return true;}
    public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
    public void onSurfaceTextureUpdated(SurfaceTexture t){}
    public void onAccuracyChanged(Sensor s,int a){}
    public void onSensorChanged(SensorEvent e){
        float x=e.values[0],y=e.values[1];
        if(e.sensor.getType()==Sensor.TYPE_GYROSCOPE){
            float dt=(e.timestamp-gyroStamp)*1e-9f;gyroStamp=e.timestamp;
            if(shot!=null&&dt>0&&dt<.1f){
                panX=Shot.clip(panX+y*dt*240*factor*(front?-1:1),-44,44);
                panY=Shot.clip(panY+x*dt*240*factor,-48,48);
            }return;
        }
        tilt=.82f*tilt+.18f*(Math.hypot(x,y)<2?0:(float)Math.toDegrees(Math.atan2(x,y)));
        overlay.invalidate();
    }
    void release(){
        arm(false);reset();ui.removeCallbacks(scan);ui.removeCallbacks(countdown);ui.removeCallbacks(timeout);
        automaticCountdown=false;seconds=0;if(shooting){busy=false;shooting=false;shutter.invalidate();}
        if(camera!=null){camera.close();camera=null;}
    }
    void settings(){startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    void open(){
        if(isDestroyed()||!active||camera!=null||!preview.isAvailable())return;
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){
            return;
        }
        if(editing)return;
        try{camera=new Lens(this);camera.start();}catch(Exception e){release();status="Коснитесь для перезапуска";}
    }
    void started(){
        manualEV=false;reset();flash.invalidate();setZoom(shootingMode==1?camera.min:1);ui.postDelayed(scan,450);
    }
    void setZoom(float z){
        Lens l=camera;if(l==null||l.session==null)return;
        factor=l.z=Shot.clip(z,l.min,l.max);canZoom=factor<l.max-.02;zoomButtons();l.repeat();
    }
    Runnable ramp=new Runnable(){public void run(){
        if(!zooming||camera==null)return;
        setZoom(Math.min(goal,factor*1.11f));
        if(factor<goal-.01){ui.postDelayed(this,35);return;}
        zooming=false;done=true;steady=0;sample=null;previousFrame=null;magic.setContentDescription("Повторить поиск");magic.invalidate();
        camera.focus(shot!=null?shot.focusX:.5f,shot!=null?shot.focusY:.5f);
    }};
    void follow(Guide.Sample s,Shot q){
        Guide.Sample prev=sample;sample=s;
        if(finding&&q!=null){shot=q;finding=false;steady=0;
            if(!manualEV&&metrics!=null)setEv(q.region==null?metrics.ev():q.region.ev());return;}
        if(shot==null||dragging||zooming)return;
        if(shot.misses>0){
            steady=0;readySince=0;
            if(watch&&!armed&&!pinned&&watchedFrame!=null&&shot.misses>=28){reset();setZoom(base);}
            return;
        }
        if(!done){
            
            if(shot.misses!=0||Math.abs(shot.x-.5)>tolerance()||Math.abs(shot.y-.5)>tolerance()){steady=0;return;}
            if(movement>18){steady=0;return;}if(++steady>=6){zooming=true;goal=Scene.zoom(base,shot.size,ceiling());ramp.run();}
        }else if(error()<=tolerance()&&prev!=null&&movement<12&&Math.hypot(prev.x-s.x,prev.y-s.y)<.045)steady++;else steady=0;
    }
    void choices(Shot[] items,int[] pixels,int token){
        choosing=true;
        LinearLayout row=new LinearLayout(this);row.setPadding(dp(6),dp(10),dp(6),dp(12));
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("Выберите кадр").setView(row).setNegativeButton("Отмена",null).create();
        for(Shot q:items){
            int w=Math.round(336*q.size),h=Math.round(448*q.size);
            int x=Math.max(0,Math.min(336-w,Math.round(336*q.x-w/2f)));
            int y=Math.max(0,Math.min(448-h,Math.round(448*q.y-h/2f)));
            Bitmap b=Bitmap.createBitmap(pixels,y*336+x,336,w,h,Bitmap.Config.ARGB_8888);
            int[] params=(q.region!=null?q.region:Scene.inspect(pixels,336,448,q)).grade();
            ImageView image=new ImageView(this);
            image.setImageBitmap(Grade.render(b,params,ratios[format],false,"",0));b.recycle();
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout tile=new LinearLayout(this);tile.setOrientation(1);tile.setPadding(dp(3),0,dp(3),0);tile.addView(image,-1,dp(132));
            TextView label=new TextView(this);label.setTextColor(WHITE);label.setGravity(Gravity.CENTER);label.setTextSize(12);
            label.setText(q.title+"\n"+String.format(new Locale("ru"),"%.1f×",Scene.zoom(base,q.size,ceiling())));tile.addView(label,-1,dp(58));
            row.addView(tile,new LinearLayout.LayoutParams(0,-2,1));
            tile.setOnClickListener(v->{if(epoch==token&&camera!=null){learn(q,items);choosing=false;compare=false;follow(sample,q);overlay.invalidate();}dlg.dismiss();});
        }
        dlg.setOnDismissListener(d->{if(epoch==token&&choosing)reset();});dlg.show();
    }
    Runnable scan=new Runnable(){public void run(){
        if(camera==null)return;
        boolean hot=getSystemService(PowerManager.class).getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_MODERATE;
        ui.postDelayed(this,shot!=null?(hot?200:zooming?56:88):hot?700:watch?390:530);
        if(choosing||!hasWindowFocus())return;
        if(analyzing||busy||dragging||(seconds>0&&!automaticCountdown))return;
        boolean search=finding;Shot tracked=shot;
        final float rel=tracked!=null&&base>0?factor/base:1,px=panX,py=panY;panX=panY=0;
        if(finding||watch&&shot==null){vision.preferClose=getPreferences(0).getFloat("close",0);vision.preferSide=getPreferences(0).getFloat("side",0);}
        final int kind=shootingMode,id=epoch;
        final float start=factor,limit=ceiling(),cropX=dx(),cropY=dy();final int[] prev=previousFrame;
        final boolean monitor=watch&&!hot&&!finding&&shot==null&&factor<ceiling()&&SystemClock.elapsedRealtime()>nextWatch;
        final int[] seen=watchedFrame;
        Bitmap frame;try{frame=preview.getBitmap(336,448);}catch(RuntimeException e){return;}
        if(frame==null)return;
        analyzing=true;
        worker.execute(()->{
            int[] rgb=new int[336*448];frame.getPixels(rgb,0,336,0,0,336,448);
            Guide.Sample s=Guide.measure(rgb,336,448);
            float delta=Scene.difference(prev,rgb);
            Scene stats=Scene.inspect(rgb,336,448,new Shot(.5f,.5f,1,""));
            boolean suggest=monitor&&delta<8&&stats.edges>5&&stats.white<.3&&stats.light>25&&Scene.difference(seen,rgb)>22;
            Shot[] picks=search||suggest?vision.rank(rgb,kind,start,hot,limit,cropX,cropY):null;
            if(tracked!=null)tracked.track(rgb,rel,px,py);
            frame.recycle();
            ui.post(()->{analyzing=false;if(id==epoch){previousFrame=rgb;movement=delta;metrics=stats;
                if(suggest){watchedFrame=rgb;nextWatch=SystemClock.elapsedRealtime()+4800;finding=true;base=start;magic.invalidate();}
                if(search&&compare&&active&&camera!=null){sample=s;choices(picks,rgb,id);return;}
                follow(s,picks==null?null:picks[0]);
                if(automaticCountdown&&seconds>0&&!"Можно снимать".equals(advice())){seconds=0;ui.removeCallbacks(countdown);automaticCountdown=false;arm(true);}
                autoCheck();overlay.invalidate();}});
        });
    }};
    void say(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    void showLast(){
        if(last==null){say("Здесь будет последнее фото");return;}
        try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(last,"image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
        catch(Exception e){say("Откройте альбом Rakurs в галерее");}
    }
    void begin(){
        if(camera==null||camera.session==null||busy||zooming||editing)return;
        arm(false);seconds=delay;tick.run();
    }
    Runnable timeout=()->{if(shooting){release();open();say("Повторите снимок");}};
    Runnable countdown=()->{if(seconds>0){seconds--;Main.this.tick.run();}};
    Runnable tick=new Runnable(){public void run(){
        overlay.invalidate();
        if(seconds>0){ui.postDelayed(countdown,1000);return;}
        if(camera==null)return;
        if(automaticCountdown&&(!hasWindowFocus()||!"Можно снимать".equals(advice()))){automaticCountdown=false;arm(true);return;}
        automaticCountdown=false;busy=shooting=true;shutter.invalidate();
        ui.postDelayed(timeout,9000);
        try{camera.snap();}catch(Exception e){timeout.run();}
    }};
    void received(byte[] data,boolean mirror){
        ui.removeCallbacks(timeout);shooting=false;
        studio.store(data,mirror,format,factor);
    }
    interface Writer{void save(OutputStream os)throws Exception;}
    Uri write(String ext,Writer writer)throws Exception{
        ContentResolver cr=getContentResolver();ContentValues v=new ContentValues();
        v.put("_display_name","Rakurs_"+System.currentTimeMillis()+"."+ext);
        v.put("mime_type",ext.equals("jpg")?"image/jpeg":"image/x-adobe-dng");v.put("relative_path","Pictures/Rakurs");v.put("is_pending",1);
        Uri uri=cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException();
        try{
            try(OutputStream os=cr.openOutputStream(uri)){writer.save(os);}
            v.clear();v.put("is_pending",0);if(cr.update(uri,v,null,null)<1)throw new IOException();return uri;
        }catch(Exception|OutOfMemoryError ex){cr.delete(uri,null,null);throw ex;}
    }
    class Overlay extends View{
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Overlay(){super(Main.this);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create("sans-serif-medium",0));}
        protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2;
            if(w<=0)return;
            float l=w*(1-dx())/2,t=h*(1-dy())/2;
            p.setStyle(Paint.Style.FILL);p.setColor(0xea000000);
            c.drawRect(0,0,l,h,p);c.drawRect(w-l,0,w,h,p);c.drawRect(0,0,w,t,p);c.drawRect(0,h-t,w,h,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(.6f));p.setColor(0x33ffffff);
            if(lines)for(int i=1;i<=2;i++){float a=l+(w-2*l)*i/3,b=t+(h-2*t)*i/3;c.drawLine(a,t,a,h-t,p);c.drawLine(l,b,w-l,b,p);}
            String msg=advice();boolean ready=msg.equals("Можно снимать");
            if(shutter.isSelected()!=ready){shutter.setSelected(ready);shutter.invalidate();if(ready)performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);}
            if(ready)msg="Отличный кадр, держите телефон ровно";
            if(shot!=null&&!zooming&&shot.misses==0)msg=msg.startsWith(shot.title)?msg.substring(shot.title.length()).replace("·","").trim():msg;
            if(!hint.getText().toString().equals(msg)){hint.setText(msg);hint.setTextColor(finding?MINT:shot!=null?WHITE:0xff99989e);}
            if(finding){
                c.drawColor(0x55000000);float y=(SystemClock.elapsedRealtime()%1300)/1300f*h;
                p.setStyle(Paint.Style.FILL);p.setColor(0x22ffd600);c.drawRect(0,y-dp(9),w,y,p);
                p.setColor(MINT);c.drawRect(0,y,w,y+dp(1),p);postInvalidateOnAnimation();
            }
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(1.3f));p.setColor(0xc0ffffff);
            c.drawLine(cx-w*.2f,cy,cx+w*.2f,cy,p);c.save();c.rotate(tilt,cx,cy);
            p.setColor(Math.abs(tilt)<3?MINT:0xbbffffff);c.drawLine(cx-w*.2f,cy,cx+w*.2f,cy,p);c.restore();
            if(Math.abs(tilt)<3){p.setColor(0xff82dd68);c.drawLine(cx,cy-dp(4),cx,cy+dp(4),p);}
            if(shot!=null){
                float span=shot.size*shot.magnification;float a=Math.min(w*span*dx()/2,w/2-dp(2)),b=Math.min(h*span*dy()/2,h/2-dp(2)),x=shot.x*w,y=shot.y*h;
                if(!done||error()>tolerance()||shot.misses>0){
                    if(paintX<0||dragging){paintX=x;paintY=y;}
                    paintX+=(x-paintX)*.32f;paintY+=(y-paintY)*.32f;
                    if(Math.hypot(paintX-x,paintY-y)>1)postInvalidateOnAnimation();
                    x=paintX;y=paintY;
                    p.setStrokeWidth(dp(2.5f));p.setColor(shot.misses>0?0x88ffffff:MINT);p.setShadowLayer(dp(7),0,0,0x88ffda00);
                    c.drawRoundRect(x-a,y-b,x+a,y+b,dp(10),dp(10),p);p.clearShadowLayer();
                }
                String name=shot.title,side=ready?"Готово":"";
                float u=shot.x-.5f,v=shot.y-.5f;
                if(shot.misses==0&&!zooming&&Math.max(Math.abs(u),Math.abs(v))>tolerance())side=new String[]{"→","↘","↓","↙","←","↖","↑","↗"}[(8+(int)Math.round(Math.atan2(v,u)*4/Math.PI))%8];
                p.setTextSize(dp(12));p.setStyle(Paint.Style.FILL);
                float left=p.measureText(name),right=side.isEmpty()?0:p.measureText(side)+dp(23),half=(left+right)/2+dp(13);
                float middle=done||zooming||y+b>h-dp(113)?cx:Shot.clip(x,half,w-half);
                float baseY=done||zooming||y+b>h-dp(113)?dp(27):y+b+dp(23);
                p.setColor(0xb51b1a1c);c.drawRoundRect(middle-half,baseY-dp(15),middle+half,baseY+dp(15),dp(16),dp(16),p);
                p.setColor(WHITE);c.drawText(name,middle-right/2,baseY+dp(4),p);
                if(right>0){float div=middle+(left-right)/2+dp(11);p.setColor(0x55ffffff);p.setStrokeWidth(1);c.drawLine(div,baseY-dp(6),div,baseY+dp(6),p);
                    p.setColor(ready?MINT:WHITE);c.drawText(side,middle+left/2+dp(11),baseY+dp(4),p);}
            }
            p.setStyle(Paint.Style.FILL);if(armed&&readySince>0){p.setColor(MINT);c.drawRect(0,h-dp(3),w*Math.min(1,(SystemClock.elapsedRealtime()-readySince)/1500f),h,p);}
            if(seconds>0){p.setTextSize(dp(74));p.setShadowLayer(10,0,2,DARK);p.setColor(WHITE);c.drawText(""+seconds,cx,cy+dp(24),p);p.clearShadowLayer();}
        }
    }
}
