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
import org.json.JSONArray;
import java.util.concurrent.*;
import java.util.*;

public class Main extends Activity {
    static final int GREEN=0xffbafa91, DARK=0xff101412, CARD=0xff202622, GREY=0xffbdc7bf;
    SharedPreferences prefs;
    JSONArray library;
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
    ExecutorService workers=Executors.newFixedThreadPool(2);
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
        prefs=getSharedPreferences("library",0);
        try{library=new JSONArray(prefs.getString("list","[]"));}catch(Exception e){library=new JSONArray();}
        root=new FrameLayout(this);
        root.setOnApplyWindowInsetsListener((v,i)->{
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
            page.addView(label("Allow video access to see folders on this device, or use Add videos to choose individual files.\n",16,GREY));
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
            try(Cursor c=getContentResolver().query(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,fields,null,null,"_display_name ASC")){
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
                        LinearLayout row=box(true);
                        row.setBackground(shape(CARD,16));
                        row.setPadding(dp(16),dp(15),dp(16),dp(15));
                        if(files==null){
                            String path=paths.get(i);
                            row.addView(label(new java.io.File(path).getName()+"   ›",18,GREEN));
                            row.addView(label(path+"  ·  "+groups.get(path).size()+" videos",13,GREY));
                        }else{
                            Clip clip=files.get(i);
                            int pos=prefs.getInt(clip.uri.toString(),0);
                            row.addView(label(clip.title,16,Color.WHITE));
                            row.addView(label((pos>0?"Resume "+time(pos)+"  /  ":"")+time(clip.duration),14,GREEN));
                        }
                        return row;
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
    void transform(){
        if(video==null || video.getWidth()==0 || video.getHeight()==0)return;
        float w=root.getWidth()-root.getPaddingLeft()-root.getPaddingRight();
        float h=root.getHeight()-root.getPaddingTop()-root.getPaddingBottom();
        float x=w/video.getWidth(),y=h/video.getHeight();
        float sx=mode==2?x:mode==1?Math.max(x,y):zoom;
        float sy=mode==2?y:sx;
        float dx=Math.max(0,(video.getWidth()*sx-w)/2);
        float dy=Math.max(0,(video.getHeight()*sy-h)/2);
        offsetX=Math.max(-dx,Math.min(dx,offsetX));
        offsetY=Math.max(-dy,Math.min(dy,offsetY));
        video.setScaleX(sx);video.setScaleY(sy);
        video.setTranslationX(offsetX);video.setTranslationY(offsetY);
        resize.setText(mode==2?"Stretch":mode==1?"Fill":zoom==1?"Fit":Math.round(zoom*100)+"%");
    }
    void resetSize(int choice){
        mode=choice;zoom=1;offsetX=offsetY=0;transform();
    }
    void gestures(View layer,GestureDetector taps){
        ScaleGestureDetector pinch=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector d){
                float before=video.getScaleX();
                mode=0;
                zoom=Math.max(.5f,Math.min(5f,before*d.getScaleFactor()));
                float x=d.getFocusX()-layer.getWidth()/2f,y=d.getFocusY()-layer.getHeight()/2f;
                offsetX=x+(offsetX-x)*zoom/before;
                offsetY=y+(offsetY-y)*zoom/before;
                transform();
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        layer.setOnTouchListener(new View.OnTouchListener(){
            float x,y;
            public boolean onTouch(View v,MotionEvent e){
                pinch.onTouchEvent(e);
                taps.onTouchEvent(e);
                if(e.getActionMasked()==MotionEvent.ACTION_MOVE && e.getPointerCount()==1){
                    offsetX+=e.getX()-x;offsetY+=e.getY()-y;transform();
                }
                int i=e.getActionMasked()==MotionEvent.ACTION_POINTER_UP && e.getActionIndex()==0?1:0;
                x=e.getX(i);y=e.getY(i);
                return true;
            }
        });
    }
    void home(){
        generation++;
        if(video!=null){save(); video.stopPlayback();}
        root.setOnTouchListener(null);dragging=false;video=null; current=null; player=null;
        handler.removeCallbacksAndMessages(null);
        root.setSystemUiVisibility(0);
        root.removeAllViews(); root.setBackgroundColor(DARK);
        LinearLayout page=box(true); page.setGravity(Gravity.TOP);
        page.setPadding(dp(20),dp(24),dp(20),0); root.addView(page);
        LinearLayout head=box(false);
        flex(head,label("Luma",34,Color.WHITE));
        head.addView(button("＋  Add videos",true,v->{
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("video/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
            startActivityForResult(pick,1);
        }));
        page.addView(head);
        LinearLayout tabs=box(false);
        tabs.setPadding(0,dp(18),0,dp(6));
        flex(tabs,button("Folders",folders,v->{folders=true;selected=null;home();}));
        tabs.addView(new Space(this),dp(8),1);
        flex(tabs,button("My videos",!folders,v->{folders=false;selected=null;home();}));
        page.addView(tabs);
        if(folders){browse(page);return;}
        TextView heading=label("LIBRARY   /   "+library.length(),12,GREEN);
        heading.setLetterSpacing(.12f); heading.setPadding(0,dp(32),0,dp(16)); page.addView(heading);
        ScrollView scroll=new ScrollView(this); page.addView(scroll);
        LinearLayout rows=box(true); scroll.addView(rows);
        if(library.length()==0){
            ImageView logo=new ImageView(this); logo.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
            rows.addView(logo,new LinearLayout.LayoutParams(-1,dp(78)));
            TextView hint=label("\nYour library is empty\n",23,Color.WHITE); hint.setGravity(17);rows.addView(hint);
            hint=label("Tap Add videos to choose files.\nYour videos stay on your device.",16,GREY);hint.setGravity(17);rows.addView(hint);
        }
        for(int i=0;i<library.length();i++){
            final int index=i;
            Uri u=Uri.parse(library.optString(i));
            LinearLayout row=box(false); row.setBackground(shape(CARD,20));
            row.setPadding(dp(10),dp(12),0,dp(12));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.bottomMargin=dp(12);
            rows.addView(row,params);
            ImageView thumb=new ImageView(this); thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(shape(DARK,12));thumb.setClipToOutline(true);
            row.addView(thumb,dp(96),dp(72));
            LinearLayout info=box(true); info.setPadding(dp(12),0,0,0);flex(row,info);
            TextView title=label(prefs.getString("n"+u,"Video"),16,Color.WHITE); title.setMaxLines(2);info.addView(title);
            int pos=prefs.getInt(u.toString(),0);
            info.addView(label(pos>0?"Resume  "+time(pos):"Play video",13,GREEN));
            row.setOnClickListener(v->open(u));
            TextView remove=button("×",false,v->new AlertDialog.Builder(this).setMessage("Remove from library? The original file will stay on your device.")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{
                    library.remove(index);prefs.edit().putString("list",library.toString()).remove("n"+u).remove(u.toString()).apply();
                    try{getContentResolver().releasePersistableUriPermission(u,1);}catch(Exception ignored){}
                    home();
                }).show());
            remove.setContentDescription("Remove from library");row.addView(remove);
            workers.execute(()->{
                MediaMetadataRetriever r=new MediaMetadataRetriever();
                try{
                    r.setDataSource(this,u);
                    if(Build.VERSION.SDK_INT<27)return; Bitmap b=r.getScaledFrameAtTime(-1,2,360,240);
                    thumb.post(()->thumb.setImageBitmap(b));
                }catch(Exception ignored){}finally{try{r.release();}catch(Exception ignored){}}
            });
        }
    }
    protected void onActivityResult(int request,int result,Intent data){
        if(result!=RESULT_OK || data==null)return;
        folders=false;selected=null;
        ClipData clips=data.getClipData();
        for(int i=0;i<(clips==null?1:clips.getItemCount());i++){
            Uri u=clips==null?data.getData():clips.getItemAt(i).getUri();
            if(u==null)continue;
            try{getContentResolver().takePersistableUriPermission(u,1);}catch(Exception ignored){}
            for(int j=library.length()-1;j>=0;j--)if(u.toString().equals(library.optString(j)))library.remove(j);
            library.put(u.toString());prefs.edit().putString("n"+u,name(u)).apply();
        }
        prefs.edit().putString("list",library.toString()).apply(); home();
    }
    String time(int ms){
        int s=Math.max(ms,0)/1000;
        return (s>=3600?s/3600+":":"")+String.format("%02d:%02d",s/60%60,s%60);
    }
    void save(){
        if(video!=null && player!=null){
            resume=video.getCurrentPosition();
            prefs.edit().putInt(current.toString(),resume).apply();
        }
    }
    Runnable hide=()->{if(video!=null && video.isPlaying()&&!dragging)controls.setVisibility(View.GONE);};
    void refresh(){
        play.setText(video.isPlaying()?"Pause":"Play");
        handler.removeCallbacks(hide); handler.postDelayed(hide,3500);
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
        current=uri; resume=prefs.getInt(uri.toString(),0);start=true;
        root.removeAllViews();root.setBackgroundColor(Color.BLACK);
        root.setSystemUiVisibility(5894);
        video=new VideoView(this); root.addView(video,new FrameLayout.LayoutParams(-1,-1,17));
        View surface=new View(this);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        controls=box(true);controls.setBackgroundColor(0x57000000);
        controls.setPadding(dp(12),dp(8),dp(12),dp(10));root.addView(controls);
        LinearLayout top=box(false);controls.addView(top);
        top.addView(button("‹  Library",false,v->home()));
        TextView title=label("   "+name(uri),16,Color.WHITE);title.setSingleLine();flex(top,title);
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
            .setItems(new String[]{"Fit · reset zoom","Fill · crop edges","Stretch to screen"},(d,i)->resetSize(i)).show());
        bottom.addView(resize);
        resetSize(0);
        surface.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->transform());
        video.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->transform());
        TextView tip=label("Pinch to zoom",13,GREY);tip.setGravity(17);flex(bottom,tip);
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
                if(current==uri)jump(e.getX()<root.getWidth()/2?-10000:10000);return true;
            }
        });
        gestures(surface,taps);
        video.setOnErrorListener((m,a,b)->{
            player=null;home();Toast.makeText(this,"Cannot open video. Check file access or codec support.",1).show();return true;
        });
        video.setOnPreparedListener(m->{
            player=m;seek.setMax(video.getDuration());
            if(resume>0 && resume<video.getDuration()-1000)video.seekTo(resume);
            if(start)video.start(); refresh();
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
    public void onBackPressed(){if(video!=null)home();else if(folders && selected!=null){selected=null;home();}else super.onBackPressed();}
    protected void onDestroy(){handler.removeCallbacksAndMessages(null);scanner.shutdownNow();workers.shutdownNow();super.onDestroy();}
}
