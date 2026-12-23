package photo.rakurs;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
class Studio {
 Main m; File dir; SharedPreferences db;
 Studio(Main main){m=main;dir=new File(m.getFilesDir(),"album");dir.mkdirs();db=m.getSharedPreferences("edits",0);}
 void pick(){m.arm(false);try{m.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),84);}catch(Exception e){m.say("Не удалось открыть галерею");}}
 void importPhoto(Uri uri){m.busy=true;m.worker.execute(()->{
  try(InputStream input=m.getContentResolver().openInputStream(uri)){copy(input,false,-1,0);}catch(Exception e){error();}
 });}
 void store(byte[] data,boolean mirror,int format,float zoom){m.worker.execute(()->{try{copy(new ByteArrayInputStream(data),mirror,format,zoom);}catch(Exception e){error();}});}
 void error(){m.ui.post(()->{m.busy=false;m.shutter.invalidate();m.say("Не удалось добавить фото");});}
 void copy(InputStream input,boolean mirror,int format,float zoom)throws Exception{
  String key=""+System.currentTimeMillis();File f=new File(dir,key);
  try(FileOutputStream os=new FileOutputStream(f)){byte[] b=new byte[32768];int n;while((n=input.read(b))!=-1)os.write(b,0,n);}catch(Exception e){f.delete();throw e;}
  db.edit().putBoolean(key+"m",mirror).putInt(key+"f",format).putFloat(key+"z",zoom).apply();
  m.ui.post(()->{m.busy=false;m.shutter.invalidate();if(m.active&&!m.isDestroyed())edit(f);});
 }
 Bitmap read(File f,int limit)throws IOException{
  return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f),(d,info,s)->{
   d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);int w=info.getSize().getWidth(),h=info.getSize().getHeight();
   double scale=Math.min(1,Math.min(limit/(double)Math.max(w,h),Math.sqrt(15000000./((long)w*h))));
   d.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
  });
 }
 Dialog page(){
  m.editing=true;m.release();Dialog d=new Dialog(m,android.R.style.Theme_Material_NoActionBar);
  d.setOnDismissListener(x->{m.editing=false;if(!m.isDestroyed()&&!m.worker.isShutdown()){m.thumbnail();m.open();}});return d;
 }
 LinearLayout root(Dialog d){
  LinearLayout r=new LinearLayout(m);r.setOrientation(1);r.setBackgroundColor(Main.DARK);r.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});d.setContentView(r);return r;
 }
 void album(){
  Dialog d=page();LinearLayout r=root(d);LinearLayout bar=m.row(r,56);
  m.button(bar,"‹ Камера",15,d::dismiss);m.button(bar,"+ Импорт",15,()->{d.dismiss();pick();}).setTextColor(Main.MINT);
  File[] files=dir.listFiles();if(files==null)files=new File[0];Arrays.sort(files,Collections.reverseOrder());final File[] list=files;
  if(list.length==0){TextView t=new TextView(m);t.setGravity(17);t.setText("Здесь будут ваши снимки");r.addView(t,-1,-1);}
  GridView g=new GridView(m);g.setNumColumns(3);g.setAdapter(new BaseAdapter(){
   public int getCount(){return list.length;} public Object getItem(int i){return list[i];}public long getItemId(int i){return i;}
   public View getView(int i,View old,ViewGroup parent){
    ImageView im=old==null?new ImageView(m):(ImageView)old;im.setLayoutParams(new AbsListView.LayoutParams(-1,m.dp(154)));
    im.setScaleType(ImageView.ScaleType.CENTER_CROP);im.setTag(list[i]);im.setImageDrawable(null);
    m.worker.execute(()->{try{Bitmap b=read(list[i],300);m.ui.post(()->{if(im.getTag()==list[i])im.setImageBitmap(b);});}catch(Exception ignored){}});
    im.setOnClickListener(v->{d.dismiss();edit(list[i]);});return im;
   }
  });r.addView(g,-1,-1);d.show();
 }
 void edit(File f){new Editor(f);}
 class Editor {
  Dialog d;File file;String id,label;float ratio;boolean mirror;int[] values=new int[30];int current,rev;boolean saving;
  Bitmap original,display;ImageView photo;LinearLayout options;HorizontalScrollView strip;SeekBar slider;TextView caption;
  ArrayDeque<int[]> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
  TextView[] tabs=new TextView[4];Art back,forward;int section;
  Editor(File f){
   file=f;id=f.getName();int fmt=db.getInt(id+"f",-1);ratio=fmt<0?0:m.ratios[fmt];mirror=db.getBoolean(id+"m",false);
   float z=db.getFloat(id+"z",0);label=z==0?"РАКУРС":android.os.Build.MODEL+"   /   "+String.format(Locale.US,"%.1f×",z)+"   /   "+m.formats[fmt];
   String[] data=db.getString(id,"").split(",");if(data.length==30)for(int i=0;i<30;i++)values[i]=Integer.parseInt(data[i]);
   d=page();LinearLayout r=root(d);
   boolean automatic=data.length!=30;
   photo=new ImageView(m);photo.setScaleType(ImageView.ScaleType.FIT_CENTER);r.addView(photo,new LinearLayout.LayoutParams(-1,0,1));
   photo.setPadding(m.dp(16),m.dp(8),m.dp(16),m.dp(12));
   photo.setOnTouchListener((v,e)->{if(original!=null&&display!=null)photo.setImageBitmap(e.getActionMasked()==0||e.getActionMasked()==2?original:display);return true;});
   LinearLayout rail=new LinearLayout(m);rail.setPadding(m.dp(3),m.dp(3),m.dp(3),m.dp(3));rail.setBackground(Art.pill(0xff19191b,m.dp(26)));
   LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(Math.min(m.dp(306),m.getResources().getDisplayMetrics().widthPixels-m.dp(26)),m.dp(37));rp.gravity=17;r.addView(rail,rp);
   String[] names={"Стили","Правки","Эффекты","Рамки"};
   for(int i=0;i<4;i++){int j=i;tabs[i]=m.button(rail,names[i],12,()->tab(j));}

   caption=new TextView(m);caption.setGravity(17);caption.setTextColor(Main.MINT);caption.setText("Загрузка…");r.addView(caption,-1,m.dp(29));
   slider=new SeekBar(m);slider.setProgressTintList(android.content.res.ColorStateList.valueOf(Main.MINT));slider.setThumbTintList(android.content.res.ColorStateList.valueOf(Main.MINT));r.addView(slider,-1,m.dp(43));slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onStartTrackingTouch(SeekBar s){change();}public void onStopTrackingTouch(SeekBar s){persist();}
    public void onProgressChanged(SeekBar s,int n,boolean user){if(user){values[current]=n;render();}}
   });
   strip=new HorizontalScrollView(m);strip.setHorizontalScrollBarEnabled(false);options=new LinearLayout(m);strip.addView(options);
   LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,m.dp(111));sp.topMargin=m.dp(24);sp.bottomMargin=m.dp(13);r.addView(strip,sp);
   LinearLayout row=m.row(r,74);row.setPadding(m.dp(15),m.dp(12),m.dp(15),m.dp(18));
   TextView trash=m.button(row,"Удалить",13,()->{if(!saving)new AlertDialog.Builder(m).setMessage("Удалить оригинал из Ракурса?").setPositiveButton("Удалить",(a,k)->{if(file.delete()){db.edit().remove(id).remove(id+"m").remove(id+"z").remove(id+"f").apply();d.dismiss();}else m.say("Ошибка удаления");}).setNegativeButton("Отмена",null).show();});
   trash.setBackground(Art.pill(0xff19191b,m.dp(24)));
   TextView u=m.button(row,"",12,()->history(undo,redo));back=Art.put(u,m,"undo","Отменить");m.fixed(u,44);
   TextView v=m.button(row,"",12,()->history(redo,undo));forward=Art.put(v,m,"redo","Повторить");m.fixed(v,44);
   TextView save=m.button(row,"✓  Сохранить",14,()->save(false));save.setTextColor(Main.DARK);save.setTypeface(Typeface.DEFAULT_BOLD);save.setBackground(Art.pill(Main.MINT,m.dp(24)));
   save.setOnLongClickListener(view->{new AlertDialog.Builder(m).setItems(new String[]{"Сохранить и отправить","Сбросить правки","Вернуться к камере"},(a,k)->{if(k==0)save(true);if(k==1){change();values=new int[30];refresh();}if(k==2)d.dismiss();}).show();return true;});
   d.show();tab(0);
   m.worker.execute(()->{try{Bitmap b=read(f,1050);
     Bitmap small=Bitmap.createScaledBitmap(b,168,224,true);
     int[] px=new int[168*224];small.getPixels(px,0,168,0,0,168,224);
     int[] grade=Scene.inspect(px,168,224,new Shot(.5f,.5f,1,"")).grade();
     if(small!=b)small.recycle();m.ui.post(()->{if(d.isShowing()&&!m.isDestroyed()){original=b;if(automatic&&undo.isEmpty()){values=grade;persist();}tab(section);render();}});}catch(Exception|OutOfMemoryError e){m.ui.post(()->m.say("Не удалось открыть фото"));}});
  }
  void persist(){StringBuilder s=new StringBuilder();for(int i:values)s.append(i).append(',');db.edit().putString(id,s.toString()).apply();}
  void change(){undo.push(values.clone());if(undo.size()>60)undo.removeLast();redo.clear();arrows();}
  void history(ArrayDeque<int[]> from,ArrayDeque<int[]> to){if(!from.isEmpty()){to.push(values);values=from.pop();refresh();}}
  void arrows(){back.tint=!undo.isEmpty();forward.tint=!redo.isEmpty();back.invalidateSelf();forward.invalidateSelf();}
  void refresh(){persist();arrows();select(current);render();}
  void highlight(){
   int chosen=section==0?values[0]:section==3?values[25]:current;
   for(int j=0;j<options.getChildCount();j++){
    LinearLayout tile=(LinearLayout)options.getChildAt(j);boolean sel=chosen==(Integer)tile.getTag();
    TextView title=(TextView)tile.getChildAt(1);title.setTextColor(sel?Main.MINT:0xffa3a1a6);
    View preview=tile.getChildAt(0);
    android.graphics.drawable.GradientDrawable outline=Art.pill(0,m.dp(9));if(sel)outline.setStroke(m.dp(2),Main.MINT);
    preview.setForeground(outline);
    if(sel)strip.post(()->{if(tile.getParent()==options)strip.smoothScrollTo(tile.getLeft()+(tile.getWidth()-strip.getWidth())/2,0);});
   }
   for(int j=0;j<4;j++){
    TextView t=tabs[j];t.setTextColor(j==section?Main.WHITE:0xffa9a7aa);
    t.setBackground(Art.pill(j==section?0xff39393b:0,m.dp(20)));t.setTypeface(j==section?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
    boolean modified=false;
    for(int i=0;i<values.length;i++)if(values[i]!=0&&(i==0?0:i==25?3:i>=17&&i<=24?2:1)==j)modified=true;
    android.graphics.drawable.GradientDrawable dot=Art.pill(modified&&j!=section?Main.MINT:0,m.dp(3));dot.setBounds(0,0,m.dp(4),m.dp(4));t.setCompoundDrawables(null,null,dot,null);
   }
  }
  void select(int i){
   current=i;caption.setVisibility(i==0||i==25?View.GONE:View.VISIBLE);slider.setVisibility(i==0||i==25||i==26?View.GONE:View.VISIBLE);highlight();
   slider.setMin(i>=17&&i<=24||i==10?0:-100);slider.setMax(100);slider.setProgress(values[i]);caption();
  }
  String[] colors={"Красный","Жёлтый","Зелёный","Бирюзовый","Синий","Пурпурный","Все цвета"};
  void caption(){caption.setText(Grade.labels[current]+"   "+(current==0?Grade.styles[values[0]]:current==25?Grade.frames[values[25]]:current==26?colors[values[26]]:String.valueOf(values[current])));}
  void tab(int k){
   section=k;options.removeAllViews();strip.scrollTo(0,0);options.setPadding(m.dp(12),0,m.dp(12),0);
   int[] indices={1,2,3,4,5,6,7,8,9,10,11,12,13,26,14,15,16,27,28,29};
   int n=k==0?Grade.styles.length:k==1?indices.length:k==2?8:Grade.frames.length;
   select(k==0?0:k==1?1:k==2?17:25);
   for(int j=0;j<n;j++){
    int i=j,key=k==0?0:k==1?indices[j]:k==2?17+j:25;
    LinearLayout t=new LinearLayout(m);t.setGravity(17);t.setOrientation(1);t.setTag(k==0||k==3?i:key);
    ImageView img=new ImageView(m);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setBackground(Art.pill(0xff1a1a1c,m.dp(9)));img.setClipToOutline(true);
    int width=k==0||k==3?70:84;
    t.addView(img,m.dp(width),m.dp(88));
    TextView title=new TextView(m);title.setGravity(17);title.setSingleLine();title.setAutoSizeTextTypeUniformWithConfiguration(8,10,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    title.setText((k==0?Grade.styles[j]:k==3?Grade.frames[j]:Grade.labels[key]).toUpperCase(new Locale("ru")));
    t.addView(title,-1,m.dp(23));
    if(original!=null){
     Bitmap b=Bitmap.createScaledBitmap(original,150,200,true);int[] p=values.clone();
     if(k==0){if(j==0)p=new int[30];p[0]=j;p[25]=0;}else if(k==3)p[25]=j;else if(key!=26)p[key]=45;
     img.setImageBitmap(Grade.render(b,p,0,mirror,label,file.lastModified()));
     if(k==3)img.setScaleType(ImageView.ScaleType.FIT_CENTER);
    }
    t.setOnClickListener(v->{
     if(key==26){new AlertDialog.Builder(m).setItems(colors,(a,z)->{change();values[26]=z;select(26);refresh();}).show();return;}
     if(k==0||k==3){change();if(k==0&&i==0)values=new int[30];values[key]=i;persist();render();}select(key);
    });
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(m.dp(width),-1);lp.rightMargin=m.dp(10);options.addView(t,lp);
   }highlight();
  }
  void render(){
   if(original==null)return;caption();rev++;
   m.ui.removeCallbacks(redraw);m.ui.postDelayed(redraw,48);
  }
  Runnable redraw=()->{
   if(!d.isShowing()||m.isDestroyed())return;int seq=rev;int[] p=values.clone();
   m.worker.execute(()->{if(seq!=rev)return;try{Bitmap b=Grade.render(original,p,ratio,mirror,label,file.lastModified());m.ui.post(()->{if(seq==rev&&d.isShowing()){display=b;photo.setImageBitmap(b);}});}catch(OutOfMemoryError e){m.ui.post(()->m.say("Недостаточно памяти"));}});
  };
  void save(boolean share){
   if(saving||original==null)return;int[] p=values.clone();saving=true;persist();caption.setVisibility(View.VISIBLE);caption.setText("Сохраняю…");
   m.worker.execute(()->{
    try{
     Bitmap src=read(file,6200);Bitmap out=Grade.render(src,p,ratio,mirror,label,file.lastModified());src.recycle();
     Uri uri=m.write("jpg",os->{if(!out.compress(Bitmap.CompressFormat.JPEG,96,os))throw new IOException();});out.recycle();
     m.getPreferences(0).edit().putString("photo",uri.toString()).apply();
     m.ui.post(()->{m.last=uri;saving=false;select(current);m.say("Сохранено в Pictures/Rakurs");
      if(share&&m.active)try{m.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Отправить"));}catch(Exception ignored){}
      else if(d.isShowing())d.dismiss();});
    }catch(Exception|OutOfMemoryError ex){m.ui.post(()->{saving=false;select(current);m.say("Ошибка экспорта. Оригинал остался в альбоме");});}
   });
  }
 }
}
