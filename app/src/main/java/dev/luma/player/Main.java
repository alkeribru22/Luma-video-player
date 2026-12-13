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
    void home(){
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
                timer.setText(time(video.getCurrentPosition())+" / "+time(video.getDuration()));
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
        timer=label("Loading…",14,Color.WHITE); flex(bottom,timer);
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
        controls.addView(seek,-1,dp(40));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){dragging=true;}
            public void onStopTrackingTouch(SeekBar b){video.seekTo(b.getProgress());dragging=false;refresh();}
            public void onProgressChanged(SeekBar b,int n,boolean user){if(user)timer.setText(time(n)+" / "+time(b.getMax()));}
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
        root.setOnTouchListener((v,e)->taps.onTouchEvent(e));
        video.setOnTouchListener((v,e)->taps.onTouchEvent(e));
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
    protected void onRestart(){super.onRestart();if(video!=null)video.resume();}
    public void onBackPressed(){if(video!=null)home();else super.onBackPressed();}
    protected void onDestroy(){handler.removeCallbacksAndMessages(null);workers.shutdownNow();super.onDestroy();}
}
