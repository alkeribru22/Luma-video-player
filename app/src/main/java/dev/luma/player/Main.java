package dev.luma.player;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.util.*;

public class Main extends Activity {
    int GREEN=0xffbafa91;
    static final int DARK=0xff101412, CARD=0xff202622, GREY=0xffbdc7bf;
    SharedPreferences prefs;
    FrameLayout root;
    VideoView video;
    MediaPlayer player;
    Uri current;
    LinearLayout controls;
    SeekBar seek;
    TextView timer, play;
    boolean dragging;
    int resume;
    boolean start;
    Handler handler=new Handler(Looper.getMainLooper());

    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    LinearLayout box(boolean vertical){
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(vertical?1:0); b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    TextView label(String s,int size,int color){
        TextView t=new TextView(this);
        t.setText(s); t.setTextColor(color); t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL); return t;
    }
    TextView button(String s,boolean primary,View.OnClickListener action){
        TextView b=label(s,15,primary?DARK:Color.WHITE);
        b.setBackground(shape(primary?GREEN:CARD,30));
        b.setPadding(dp(14),0,dp(14),0); b.setMinHeight(dp(48));
        b.setGravity(Gravity.CENTER); b.setOnClickListener(action); return b;
    }
    void flex(LinearLayout row,View child){
        row.addView(child,new LinearLayout.LayoutParams(0,-2,1));
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("library",0);folders=enabled("startup");
        root=new FrameLayout(this);
        root.setOnApplyWindowInsetsListener((v,i)->{
            if(current!=null){
                v.setPadding(0,0,0,0);
                if(controls!=null && Build.VERSION.SDK_INT>=28){
                    DisplayCutout cut=i.getDisplayCutout();
                    controls.setPadding(dp(12)+(cut==null?0:cut.getSafeInsetLeft()),dp(8)+(cut==null?0:cut.getSafeInsetTop()),
                        dp(12)+(cut==null?0:cut.getSafeInsetRight()),dp(10)+(cut==null?0:cut.getSafeInsetBottom()));
                }
                return i;
            }
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
        });
        setContentView(root);
        Uri uri=state!=null?state.getParcelable("video"):getIntent().getData();
        if(uri!=null && "content".equals(uri.getScheme())) open(uri); else home();
    }
    String name(Uri u){
        try(Cursor c=getContentResolver().query(u,new String[]{"_display_name"},null,null,null)){
            if(c!=null && c.moveToFirst() && c.getString(0)!=null)return c.getString(0);
        }catch(Exception ignored){}
        return "Video";
    }
    static final String PARTIAL="android.permission.READ_MEDIA_VISUAL_USER_SELECTED";
    String permission(){return Build.VERSION.SDK_INT>=33?"android.permission.READ_MEDIA_VIDEO":"android.permission.READ_EXTERNAL_STORAGE";}
    boolean fullAccess(){return checkSelfPermission(permission())==0;}
    boolean readable(){return fullAccess() || (Build.VERSION.SDK_INT>=34 && checkSelfPermission(PARTIAL)==0);}
    boolean folders=true;
    String selected;
    int generation;
    ExecutorService scanner=Executors.newSingleThreadExecutor();
    static class Clip {
        Uri uri;
        String title;
        int duration;
        Clip(Cursor c){
            uri=ContentUris.withAppendedId(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,c.getLong(0));
            title=c.getString(1);
            duration=c.getInt(2);
        }
    }
    void requestVideos(){
        if(!shouldShowRequestPermissionRationale(permission()) && prefs.getBoolean("denied",false) && !readable()){
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
            return;
        }
        requestPermissions(Build.VERSION.SDK_INT>=34?new String[]{permission(),PARTIAL}:new String[]{permission()},7);
    }
    public void onRequestPermissionsResult(int code,String[] permissions,int[] result){
        super.onRequestPermissionsResult(code,permissions,result);
        if(code==7){
            prefs.edit().putBoolean("denied",!readable()).apply();
            if(video==null)home();
        }
    }
    void browse(LinearLayout page){
        if(!readable()){
            page.addView(label("\nBrowse videos by folder\n",23,Color.WHITE));
            page.addView(label("Allow video access to see folders on this device, or use Open video to choose a file.\n",16,GREY));
            page.addView(button("Allow access",true,v->requestVideos()));
            return;
        }
        if(!fullAccess())page.addView(button("Manage selected videos",false,v->requestVideos()));
        TextView status=label("Scanning videos…",15,GREY);
        status.setPadding(0,dp(14),0,dp(14));
        page.addView(status);
        ListView list=new ListView(this);
        list.setDividerHeight(dp(6));
        page.addView(list);
        int token=generation;
        scanner.execute(()->{
            Map<String,List<Clip>> groups=new TreeMap<>();
            boolean modern=Build.VERSION.SDK_INT>=29;
            String[] fields={"_id","_display_name","duration",modern?"relative_path":"_data"};
            try(Cursor c=getContentResolver().query(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,fields,null,null,enabled("ascending")?"_display_name ASC":"_display_name DESC")){
                if(c==null)throw new IllegalStateException();
                while(c.moveToNext()){
                    String path=c.getString(3);
                    if(!modern && path!=null)path=new java.io.File(path).getParent();
                    if(path==null || path.isEmpty())path="Other";
                    groups.computeIfAbsent(path,k->new ArrayList<>()).add(new Clip(c));
                }
            }catch(RuntimeException ex){
                status.post(()->status.setText("Cannot read videos. Check access in Android settings."));
                return;
            }
            runOnUiThread(()->{
                if(token!=generation || video!=null || isDestroyed())return;
                if(!groups.containsKey(selected==null?"":selected))selected=null;
                List<String> paths=new ArrayList<>(groups.keySet());
                List<Clip> files=selected==null?null:groups.get(selected);
                status.setText(paths.isEmpty()?"No accessible videos found":files==null?paths.size()+" folders":"‹  Folders   /   "+selected);
                if(files!=null)status.setOnClickListener(v->{selected=null;home();});
                list.setAdapter(new BaseAdapter(){
                    public int getCount(){return files==null?paths.size():files.size();}
                    public Object getItem(int i){return files==null?paths.get(i):files.get(i);}
                    public long getItemId(int i){return i;}
                    public View getView(int i,View old,ViewGroup parent){
                        LinearLayout card=box(false);
                        LinearLayout row=box(true);
                        if(enabled("thumb") && (files!=null || enabled("covers"))){
                            Clip c=files==null?groups.get(paths.get(i)).get(0):files.get(i);
                            preview(card,c.uri);
                            row.setPadding(dp(12),0,0,0);
                        }
                        flex(card,row);
                        card.setBackground(shape(CARD,16));
                        card.setPadding(dp(10),dp(10),dp(10),dp(10));
                        if(files==null){
                            String path=paths.get(i);
                            row.addView(label(new java.io.File(path).getName()+"   ›",18,GREEN));
                            row.addView(label((enabled("paths")?path+"  ·  ":"")+groups.get(path).size()+" videos",13,GREY));
                        }else{
                            Clip clip=files.get(i);
                            int pos=enabled("resume")?prefs.getInt(clip.uri.toString(),0):0;
                            TextView title=label(clip.title,16,Color.WHITE);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(title);
                            row.addView(label((pos>0?"Resume "+time(pos)+"  /  ":"")+time(clip.duration),14,GREEN));
                        }
                        return card;
                    }
                });
                list.setOnItemClickListener((parent,row,i,id)->{
                    if(files==null){selected=paths.get(i);home();}
                    else open(files.get(i).uri);
                });
            });
        });
    }
    TextView endTime,resize;
    boolean remaining;
    void displayTime(int pos){
        timer.setText(time(pos));
        int total=seek.getMax();
        endTime.setText(remaining?"−"+time(total-pos):time(total));
    }
    float zoom,offsetX,offsetY;
    int mode;
    final String[] sizes={"Best fit","Fill screen","Stretch","100% original"};
    String installed(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(Exception ex){return "1.3";}
    }
    Bounds bounds=new Bounds();
    FrameLayout viewport;
    void positionVideo(){
        int w=viewport.getWidth(),h=viewport.getHeight();
        int vw=video.getMeasuredWidth(),vh=video.getMeasuredHeight();
        if(player!=null){
            int a=player.getVideoWidth(),b=player.getVideoHeight();
            if(a>0 && b>0){
                boolean rotated=(vw>vh)!=(a>b);
                vw=rotated?b:a;vh=rotated?a:b;
            }
        }
        if(w<=0 || h<=0 || vw<=0 || vh<=0)return;
        bounds.update(w,h,vw,vh,mode,zoom,offsetX,offsetY);
        offsetX=bounds.x;offsetY=bounds.y;
        video.layout(bounds.left,bounds.top,bounds.left+bounds.width,bounds.top+bounds.height);
    }
    void transform(){
        if(video==null)return;
        positionVideo();
        resize.setText(zoom==1?(mode==3?"1:1":sizes[mode]):Math.round(zoom*100)+"%");
    }
    void resetSize(int choice){
        mode=choice;zoom=1;offsetX=offsetY=0;transform();
    }
    TextView feedback;
    final Runnable clearHint=()->feedback.setVisibility(View.GONE);
    void hint(String text){
        feedback.setText(text);
        feedback.setVisibility(View.VISIBLE);
        handler.removeCallbacks(clearHint);
        handler.postDelayed(clearHint,1100);
    }
    void gestures(View layer,GestureDetector taps){
        AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        layer.setOnTouchListener(new View.OnTouchListener(){
            float x,y,lastX,lastY,span,light;
            int action,initial,target,volume;
            public boolean onTouch(View v,MotionEvent e){
                taps.onTouchEvent(e);
                if(player==null)return true;
                int type=e.getActionMasked();
                float w=Math.max(1,v.getWidth()),h=Math.max(1,v.getHeight());
                if(type==MotionEvent.ACTION_DOWN){
                    x=e.getX();y=e.getY();action=0;span=0;
                    initial=target=video.getCurrentPosition();
                    volume=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                    light=getWindow().getAttributes().screenBrightness;
                    if(light<0)light=android.provider.Settings.System.getInt(getContentResolver(),"screen_brightness",128)/255f;
                }else if(type==MotionEvent.ACTION_UP || type==MotionEvent.ACTION_CANCEL){
                    if(action==1 && enabled("seekSwipe") && type==MotionEvent.ACTION_UP)video.seekTo(target);
                    action=0;
                }else if(e.getPointerCount()==2){
                    action=4;if(!enabled("pinch"))return true;
                    float cx=(e.getX(0)+e.getX(1)-w)/2,cy=(e.getY(0)+e.getY(1)-h)/2;
                    float distance=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));
                    if(type==MotionEvent.ACTION_MOVE && span>1){
                        float before=zoom;
                        zoom=Math.max(mode==1 || mode==2?1f:.25f,Math.min(4f,zoom*distance/span));
                        offsetX=cx+(offsetX-lastX)*zoom/before;
                        offsetY=cy+(offsetY-lastY)*zoom/before;
                        transform();hint(Math.round(zoom*100)+"%");
                    }
                    lastX=cx;lastY=cy;span=distance;
                }else if(type==MotionEvent.ACTION_MOVE && action!=4){
                    float dx=e.getX()-x,dy=y-e.getY();
                    if(action==0 && Math.hypot(dx,dy)>dp(12))
                        action=Math.abs(dx)>Math.abs(dy)?1:x<w/2?2:3;
                    if(action==1 && enabled("seekSwipe")){
                        int duration=video.getDuration();
                        target=Math.max(0,Math.min(duration,initial+Math.round(dx/w*Math.min(duration,120000))));
                        hint(time(target)+" / "+time(duration));
                    }else if(action==2 && enabled("light")){
                        WindowManager.LayoutParams attrs=getWindow().getAttributes();
                        attrs.screenBrightness=Math.max(.02f,Math.min(1f,light+dy/h));
                        getWindow().setAttributes(attrs);
                        hint("Brightness  "+Math.round(attrs.screenBrightness*100)+"%");
                    }else if(action==3 && enabled("volume")){
                        int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        int value=Math.max(0,Math.min(max,volume+Math.round(max*dy/h)));
                        try{audio.setStreamVolume(AudioManager.STREAM_MUSIC,value,0);}
                        catch(SecurityException ignored){}
                        hint("Volume  "+audio.getStreamVolume(AudioManager.STREAM_MUSIC)+" / "+max);
                    }
                }
                return true;
            }
        });
    }
    void tracks(){
        if(player==null)return;
        MediaPlayer owner=player;
        MediaPlayer.TrackInfo[] tracks=owner.getTrackInfo();
        List<String> names=new ArrayList<>();
        List<Integer> ids=new ArrayList<>();
        for(int i=0;i<tracks.length;i++){
            int type=tracks[i].getTrackType();
            if(type!=2 && type!=3 && type!=4)continue;
            names.add((type==2?"Audio":"Subtitle")+"  "+(i+1)+" · "+tracks[i].getLanguage());
            ids.add(i);
        }
        names.add("Subtitles off");
        new AlertDialog.Builder(this).setTitle("Audio & subtitles")
            .setItems(names.toArray(new String[0]),(d,index)->{
                if(player!=owner)return;
                try{
                    if(index<ids.size())owner.selectTrack(ids.get(index));
                    else for(int type:new int[]{3,4}){
                        int id=owner.getSelectedTrack(type);
                        if(id>=0)owner.deselectTrack(id);
                    }
                }catch(RuntimeException ex){hint("Track unavailable");}
            }).show();
    }
    static final String DOWNLOADS="https://raw.githubusercontent.com/alkeribru22/Luma-video-player/downloads/";
    void checkUpdate(){
        Toast.makeText(this,"Checking GitHub…",0).show();
        scanner.execute(()->{
            try{
                java.net.URLConnection c=new java.net.URL(DOWNLOADS+"version.txt").openConnection();
                c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setUseCaches(false);
                String version;
                try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()))){
                    version=reader.readLine();
                }
                String[] parts=version.split("[.]");
                if(!version.matches("[0-9]{1,4}[.][0-9]{1,4}"))throw new java.io.IOException();
                int major=Integer.parseInt(parts[0]),minor=Integer.parseInt(parts[1]);
                runOnUiThread(()->{
                    if(isFinishing() || isDestroyed())return;
                    AlertDialog.Builder result=new AlertDialog.Builder(this).setNegativeButton("Close",null);
                    String[] local=installed().split("[.]");
                    int currentMajor=Integer.parseInt(local[0]);
                    if(major>currentMajor || major==currentMajor && minor>Integer.parseInt(local[1])){
                        result.setTitle("Luma "+version+" available").setMessage("Open the preview APK download in your browser?")
                            .setPositiveButton("Download",(d,i)->{
                                try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(DOWNLOADS+"Luma-"+version+"-preview.apk")));}
                                catch(ActivityNotFoundException ex){Toast.makeText(this,"Browser unavailable",1).show();}
                            });
                    }else result.setTitle("You’re up to date").setMessage("Luma "+installed()+" Preview");
                    result.show();
                });
            }catch(Exception ex){runOnUiThread(()->Toast.makeText(this,"Could not check GitHub. Try again later.",1).show());}
        });
    }
    void home(){
        if(video!=null){
            WindowManager.LayoutParams attrs=getWindow().getAttributes();
            attrs.screenBrightness=-1;getWindow().setAttributes(attrs);
            setRequestedOrientation(-1);
        }
        generation++;
        GREEN=enabled("mint")?0xffbafa91:0xff93ceff;
        if(video!=null){save(); video.stopPlayback();}
        root.setOnTouchListener(null);dragging=false;video=null; current=null; player=null;
        handler.removeCallbacksAndMessages(null);
        screen=-2;immersive(false);
        root.removeAllViews(); root.setBackgroundColor(enabled("soft")?DARK:Color.BLACK);
        LinearLayout page=box(true); page.setGravity(Gravity.TOP);
        page.setPadding(dp(20),dp(16),dp(20),dp(82)); root.addView(page);
        LinearLayout head=box(false);
        flex(head,label("Luma",34,Color.WHITE));
        head.addView(button("Open video",true,v->{
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("video/*");
            startActivityForResult(pick,1);
        }));
        page.addView(head);
        LinearLayout tabs=box(false);
        GradientDrawable glass=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xe6414e49,0xea1c2522});
        glass.setCornerRadius(dp(36));glass.setStroke(dp(1),0x55ffffff);
        tabs.setBackground(glass);tabs.setPadding(dp(6),dp(6),dp(6),dp(6));tabs.setElevation(dp(9));
        FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        bar.setMargins(dp(18),0,dp(18),dp(12));
        root.addView(tabs,bar);
        for(int i=0;i<2;i++){
            boolean libraryTab=i==0;
            TextView tab=button(libraryTab?"Folders":"More",libraryTab==folders,v->{
                folders=libraryTab;selected=null;home();
            });
            if(libraryTab!=folders)tab.setBackgroundColor(Color.TRANSPARENT);
            flex(tabs,tab);
        }
        if(folders)browse(page);
        else {
            TextView heading=label("More",24,GREEN);
            heading.setPadding(0,dp(20),0,dp(16));page.addView(heading);
            page.addView(button("Settings   ›",false,v->settings(-1)));
        }
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==1 && result==RESULT_OK && data!=null && data.getData()!=null)open(data.getData());
    }
    boolean enabled(String key){return prefs.getBoolean(key,true);}
    final ThreadPoolExecutor previews=new ThreadPoolExecutor(2,2,0,TimeUnit.SECONDS,
        new LinkedBlockingQueue<Runnable>(48),new ThreadPoolExecutor.DiscardOldestPolicy());
    final android.util.LruCache<Uri,Bitmap> cache=new android.util.LruCache<Uri,Bitmap>(8*1024*1024){
        protected int sizeOf(Uri key,Bitmap b){return b.getByteCount();}
    };
    void preview(LinearLayout row,Uri uri){
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(shape(DARK,10));image.setClipToOutline(true);
        int width=dp(enabled("large")?112:80);
        row.addView(image,width,width*9/16);
        Bitmap hit=cache.get(uri);
        if(hit!=null){image.setImageBitmap(hit);return;}
        image.setImageResource(android.R.drawable.ic_media_play);
        image.post(()->{
            if(!image.isAttachedToWindow())return;
            previews.execute(()->{
                Bitmap frame=cache.get(uri);
                try{
                    if(frame==null && Build.VERSION.SDK_INT>=29)
                        frame=getContentResolver().loadThumbnail(uri,new android.util.Size(336,190),null);
                    else if(frame==null)
                        frame=android.provider.MediaStore.Video.Thumbnails.getThumbnail(getContentResolver(),
                            ContentUris.parseId(uri),android.provider.MediaStore.Video.Thumbnails.MINI_KIND,null);
                }catch(Exception ignored){}
                if(frame==null && Build.VERSION.SDK_INT>=27){
                    MediaMetadataRetriever reader=new MediaMetadataRetriever();
                    try{
                        reader.setDataSource(this,uri);
                        frame=reader.getScaledFrameAtTime(-1,2,336,190);
                    }catch(Exception ignored){}finally{try{reader.release();}catch(Exception ignored){}}
                }
                if(frame!=null){
                    cache.put(uri,frame);
                    Bitmap result=frame;
                    runOnUiThread(()->{if(image.isAttachedToWindow())image.setImageBitmap(result);});
                }
            });
        });
    }
    void immersive(boolean playing){
        if(Build.VERSION.SDK_INT>=28){
            WindowManager.LayoutParams lp=getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode=playing?(Build.VERSION.SDK_INT>=30?3:1):0;
            getWindow().setAttributes(lp);
        }
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(!playing);
        root.setSystemUiVisibility(playing?5894:0);
        if(playing)root.setPadding(0,0,0,0);
        root.requestApplyInsets();
    }
    int screen=-2;
    String[] sections={"Appearance","Media library","Player","Gestures","Audio","Subtitle","General","About","Thumbnails","Folders"};
    String[] summaries={"Color and contrast","Folders, previews and sorting","Video size, rotation and controls",
        "Seek, volume, brightness and zoom","Sound and channel balance","Embedded tracks and captions",
        "Playback history and startup","Version and updates","Preview images and size","Paths and folder covers"};
    void entry(LinearLayout page,String text,String detail,Runnable click){
        LinearLayout item=box(true);
        item.setPadding(dp(18),dp(15),dp(18),dp(15));
        item.setBackground(shape(CARD,18));
        item.addView(label(text,17,Color.WHITE));
        item.addView(label(detail,14,GREY));
        item.setOnClickListener(v->click.run());
        page.addView(item);page.addView(new Space(this),1,dp(7));
    }
    void option(LinearLayout page,String text,String key){
        Switch sw=new Switch(this);
        sw.setText(text);sw.setTextSize(16);sw.setTextColor(Color.WHITE);
        sw.setBackground(shape(CARD,16));sw.setPadding(dp(16),dp(16),dp(16),dp(16));
        sw.setChecked(enabled(key));
        sw.setOnCheckedChangeListener((v,on)->{
            prefs.edit().putBoolean(key,on).apply();
            if(key.equals("mint") || key.equals("soft"))settings(screen);
            if(key.equals("thumb") && !on)cache.evictAll();
        });
        page.addView(sw);page.addView(new Space(this),1,dp(7));
    }
    void choice(LinearLayout page,String name,String key,int fallback,String... options){
        int idx=prefs.getInt(key,fallback);
        entry(page,name,options[idx],()->new AlertDialog.Builder(this).setTitle(name)
            .setSingleChoiceItems(options,idx,(d,i)->{
                prefs.edit().putInt(key,i).apply();d.dismiss();settings(screen);
            }).show());
    }
    void settingsBack(){
        if(screen==-1)home();
        else settings(screen>=8?1:-1);
    }
    void settings(int index){
        screen=index;
        GREEN=enabled("mint")?0xffbafa91:0xff93ceff;
        root.removeAllViews();root.setBackgroundColor(enabled("soft")?DARK:Color.BLACK);
        ScrollView scroll=new ScrollView(this);root.addView(scroll);
        LinearLayout page=box(true);scroll.addView(page);
        page.setPadding(dp(18),dp(18),dp(18),dp(30));
        page.addView(button(index<0?"‹  More":index>=8?"‹  Media library":"‹  Settings",false,v->settingsBack()),-2,-2);
        TextView header=label(index<0?"Settings":sections[index],30,GREEN);
        header.setPadding(0,dp(18),0,dp(20));page.addView(header);
        switch(index){
            case -1:
                for(int i=0;i<8;i++){int target=i;entry(page,sections[i],summaries[i],()->settings(target));}
                break;
            case 0:option(page,"Green accent (off for blue)","mint");option(page,"Soft dark background (off for black)","soft");break;
            case 1:
                entry(page,sections[8],summaries[8],()->settings(8));
                entry(page,sections[9],summaries[9],()->settings(9));
                option(page,"Sort A–Z (off for Z–A)","ascending");
                entry(page,"Video access","Manage Android permissions",()->startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));break;
            case 2:
                choice(page,"Default video size","size",1,sizes);
                choice(page,"Orientation","orientation",0,"Follow device","Landscape","Portrait","Match video");
                choice(page,"Hide controls after","timeout",1,"2 seconds","3.5 seconds","6 seconds","Never");
                option(page,"Start playback automatically","auto");break;
            case 3:
                option(page,"Double-tap to skip","double");option(page,"Horizontal swipe to seek","seekSwipe");
                option(page,"Left swipe up or down for brightness","light");
                option(page,"Right swipe up or down for volume","volume");
                option(page,"Pinch to zoom and pan","pinch");break;
            case 4:option(page,"Play video sound","sound");
                choice(page,"Stereo balance","balance",0,"Center","Left only","Right only");break;
            case 5:option(page,"Allow automatic embedded subtitles","subs");
                entry(page,"Caption style","Android text size, color and language",()->{
                    try{startActivity(new Intent(android.provider.Settings.ACTION_CAPTIONING_SETTINGS));}
                    catch(ActivityNotFoundException ex){Toast.makeText(this,"Open Android accessibility settings",1).show();}
                });break;
            case 6:option(page,"Remember playback positions","resume");
                option(page,"Open Folders at startup (off for More)","startup");
                entry(page,"Clear playback history","Keep all video files",()->new AlertDialog.Builder(this)
                    .setMessage("Clear saved positions?").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{
                        SharedPreferences.Editor edit=prefs.edit();
                        for(String key:prefs.getAll().keySet())if(key.startsWith("content://"))edit.remove(key);
                        edit.apply();Toast.makeText(this,"History cleared",0).show();
                    }).show());break;
            case 7:page.addView(label("Luma "+installed()+" Preview\n",18,Color.WHITE));
                entry(page,"Check for updates","Check GitHub for a newer preview",this::checkUpdate);break;
            case 8:option(page,"Video thumbnails","thumb");option(page,"Large previews","large");
                entry(page,"Clear thumbnail cache","Release previews stored in memory",()->{cache.evictAll();Toast.makeText(this,"Cache cleared",0).show();});break;
            case 9:option(page,"Show folder paths","paths");option(page,"Show folder covers","covers");break;
        }
    }
    String time(int ms){
        int s=Math.max(ms,0)/1000;
        return (s>=3600?s/3600+":":"")+String.format("%02d:%02d",s/60%60,s%60);
    }
    void save(){
        if(video!=null && player!=null){
            resume=video.getCurrentPosition();
            if(enabled("resume"))prefs.edit().putInt(current.toString(),resume).apply();
        }
    }
    Runnable hide=()->{if(video!=null && video.isPlaying()&&!dragging)controls.setVisibility(View.GONE);};
    void refresh(){
        play.setText(video.isPlaying()?"Pause":"Play");
        handler.removeCallbacks(hide); int timeout=prefs.getInt("timeout",1);if(timeout<3)handler.postDelayed(hide,new int[]{2000,3500,6000}[timeout]);
    }
    Runnable tick=new Runnable(){
        public void run(){
            if(video==null)return;
            if(!dragging && player!=null){
                seek.setProgress(video.getCurrentPosition());
                displayTime(video.getCurrentPosition());
                play.setText(video.isPlaying()?"Pause":"Play");
            }
            handler.postDelayed(this,500);
        }
    };
    void open(Uri uri){
        current=uri; resume=enabled("resume")?prefs.getInt(uri.toString(),0):0;start=enabled("auto");
        root.removeAllViews();root.setBackgroundColor(Color.BLACK);
        immersive(true);
        viewport=new FrameLayout(this){
            protected void onLayout(boolean changed,int l,int t,int r,int b){
                if(this==viewport && video!=null)positionVideo();
            }
        };
        root.addView(viewport,new FrameLayout.LayoutParams(-1,-1));
        video=new VideoView(this);
        viewport.addView(video,new FrameLayout.LayoutParams(-1,-1));
        View surface=new View(this);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        controls=box(true);controls.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xb0000000,0x12000000,0xc0000000}));
        controls.setPadding(dp(12),dp(8),dp(12),dp(10));root.addView(controls);
        LinearLayout top=box(false);controls.addView(top);
        top.addView(button("‹  Library",false,v->home()));
        TextView title=label("   "+name(uri),16,Color.WHITE);title.setSingleLine();flex(top,title);
        top.addView(button("Tracks",false,v->tracks()));
        if(getPackageManager().hasSystemFeature("android.software.picture_in_picture"))
            top.addView(button("PiP",false,v->{
                try{if(player!=null)enterPictureInPictureMode(new PictureInPictureParams.Builder().build());}
                catch(Exception e){Toast.makeText(this,"Picture-in-picture unavailable",0).show();}
            }));
        controls.addView(new Space(this),new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout mid=box(false);mid.setGravity(17);controls.addView(mid);
        mid.addView(button("−10 s",false,v->jump(-10000)));
        play=button("Play",true,v->{
            if(player==null)return;
            if(video.isPlaying())video.pause();else video.start();
            refresh();
        });
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(92),dp(58));p.setMargins(dp(12),0,dp(12),0);mid.addView(play,p);
        mid.addView(button("+10 s",false,v->jump(10000)));
        controls.addView(new Space(this),new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=box(false); controls.addView(bottom);
        resize=button("Fit",false,v->new AlertDialog.Builder(this).setTitle("Video size")
            .setItems(sizes,(d,i)->resetSize(i)).show());
        bottom.addView(resize);
        resetSize(prefs.getInt("size",1));
        flex(bottom,new Space(this));
        bottom.addView(button("Rotate",false,v->setRequestedOrientation(viewport.getWidth()>viewport.getHeight()?7:6)));
        flex(bottom,new Space(this));
        bottom.addView(button("1×",false,v->{
            if(player==null)return;
            String[] speeds={"0.5","0.75","1","1.25","1.5","2"};
            new AlertDialog.Builder(this).setTitle("Playback speed").setItems(speeds,(d,i)->{
                if(player==null)return;
                boolean paused=!video.isPlaying();
                try{
                    player.setPlaybackParams(player.getPlaybackParams().setSpeed(Float.parseFloat(speeds[i])));
                    ((TextView)v).setText(speeds[i]+"×");
                }catch(Exception e){Toast.makeText(this,"Speed unavailable",0).show();}
                if(paused)video.pause();refresh();
            }).show();
        }));
        seek=new SeekBar(this);seek.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(GREEN));
        LinearLayout timeline=box(false);
        controls.addView(timeline);
        timer=label("0:00",13,Color.WHITE);
        endTime=label("0:00",13,GREEN);
        endTime.setMinHeight(dp(48));
        endTime.setMinWidth(dp(48));
        endTime.setGravity(Gravity.CENTER);
        endTime.setContentDescription("Toggle total and remaining time");
        endTime.setOnClickListener(v->{remaining=!remaining;displayTime(seek.getProgress());refresh();});
        timeline.addView(timer);flex(timeline,seek);timeline.addView(endTime);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onStopTrackingTouch(SeekBar b){video.seekTo(b.getProgress());dragging=false;refresh();}
            public void onProgressChanged(SeekBar b,int n,boolean user){if(user)displayTime(n);}
        });
        GestureDetector taps=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e){return true;}
            public boolean onSingleTapConfirmed(MotionEvent e){
                if(current==uri){controls.setVisibility(controls.isShown()?8:0);refresh();}return true;
            }
            public boolean onDoubleTap(MotionEvent e){
                if(current==uri && enabled("double"))jump(e.getX()<root.getWidth()/2?-10000:10000);return true;
            }
        });
        feedback=label("",16,Color.WHITE);
        feedback.setPadding(dp(16),dp(10),dp(16),dp(10));
        feedback.setBackground(shape(0xdb18241f,24));feedback.setVisibility(View.GONE);
        root.addView(feedback,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        gestures(surface,taps);
        video.setOnErrorListener((m,a,b)->{
            player=null;home();Toast.makeText(this,"Cannot open video. Check file access or codec support.",1).show();return true;
        });
        video.setOnPreparedListener(m->{
            float volume=enabled("sound")?1f:0f;
            int balance=prefs.getInt("balance",0);
            m.setVolume(balance==2?0:volume,balance==1?0:volume);
            if(!enabled("subs")){
                try{for(int type:new int[]{3,4}){
                    int id=m.getSelectedTrack(type);
                    if(id>=0)m.deselectTrack(id);
                }}catch(RuntimeException ignored){}
            }
            int orientation=prefs.getInt("orientation",0);
            if(orientation==3)orientation=m.getVideoWidth()>m.getVideoHeight()?1:2;
            if(orientation!=0)setRequestedOrientation(orientation==1?6:7);
            player=m;viewport.requestLayout();seek.setMax(video.getDuration());
            if(resume>0 && resume<video.getDuration()-1000)video.seekTo(resume);
            if(start)video.start();else if(resume==0)video.seekTo(1); refresh();
        });
        video.setOnCompletionListener(m->{
            prefs.edit().remove(uri.toString()).apply();resume=0;
            video.seekTo(0);controls.setVisibility(0);refresh();
        });
        video.setVideoURI(uri);tick.run();
    }
    void jump(int delta){
        if(player==null)return;
        video.seekTo(Math.max(0,Math.min(video.getDuration(),video.getCurrentPosition()+delta)));
        controls.setVisibility(0);refresh();
    }
    public void onPictureInPictureModeChanged(boolean pip,android.content.res.Configuration config){
        super.onPictureInPictureModeChanged(pip,config);
        if(video!=null)controls.setVisibility(pip?8:0);
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);save();b.putParcelable("video",current);}
    protected void onPause(){
        if(video!=null && !isInPictureInPictureMode()){
            start=player==null || video.isPlaying();save();video.pause();
        }
        super.onPause();
    }
    protected void onResume(){super.onResume();if(video!=null && start && player!=null)video.start();}
    protected void onStop(){save();player=null;if(video!=null)video.suspend();super.onStop();}
    protected void onRestart(){super.onRestart();if(video!=null)video.resume();else if(folders)home();}
    public void onBackPressed(){if(video!=null)home();else if(screen>=-1)settingsBack();else if(!folders){folders=true;home();}else if(selected!=null){selected=null;home();}else super.onBackPressed();}
    protected void onDestroy(){handler.removeCallbacksAndMessages(null);scanner.shutdownNow();previews.shutdownNow();super.onDestroy();}
}
