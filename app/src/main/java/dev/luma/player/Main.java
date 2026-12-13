package dev.luma.player;

import android.app.*;
import java.io.*;
import org.json.*;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.MediaItem;
import androidx.media3.common.VideoSize;
import androidx.media3.common.Tracks;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.PlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.ui.SubtitleView;
import androidx.media3.ui.CaptionStyleCompat;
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
    int DARK=0xff0d121b, CARD=0xff192231, GREY=0xffbdc7bf;
    SharedPreferences prefs;
    FrameLayout root;
    Screen video;
    ExoPlayer player;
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
        t.setText(s); t.setTextColor(current==null && color==Color.WHITE?ink:color); t.setTextSize(size);
        t.setGravity(Gravity.CENTER_VERTICAL); return t;
    }
    TextView button(String s,boolean primary,View.OnClickListener action){
        TextView b=label(s,15,primary?DARK:Color.WHITE);
        b.setBackground(shape(primary?GREEN:CARD,current==null || enabled("material")?30:5));
        b.setPadding(dp(14),0,dp(14),0); b.setMinHeight(dp(48));
        b.setGravity(Gravity.CENTER); b.setOnClickListener(action); return b;
    }
    void flex(LinearLayout row,View child){
        row.addView(child,new LinearLayout.LayoutParams(0,-2,1));
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        schema();prefs=getSharedPreferences("library",0);folders=enabled("startup");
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
        if(uri!=null && "content".equals(uri.getScheme())){
            if(state!=null && state.getBoolean("music")){music=true;queue.add(uri);}
            open(uri);
        }else home();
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
    boolean audioTab;
    String audioPermission(){
        return Build.VERSION.SDK_INT>=33?"android.permission.READ_MEDIA_AUDIO":"android.permission.READ_EXTERNAL_STORAGE";
    }
    void requestAudio(){
        String permission=audioPermission();
        if(prefs.getBoolean("audioDenied",false) && !shouldShowRequestPermissionRationale(permission)){
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
        }else requestPermissions(new String[]{permission},8);
    }
    ImageView icon(int resource,int color){
        ImageView icon=new ImageView(this);
        icon.setImageResource(resource);icon.setColorFilter(color);
        return icon;
    }
    ImageView action(int resource,String title,View.OnClickListener click){
        ImageView icon=icon(resource,current==null?ink:Color.WHITE);
        icon.setContentDescription(title);
        icon.setPadding(dp(12),dp(12),dp(12),dp(12));
        icon.setOnClickListener(click);
        icon.setBackground(shape(current==null?CARD:0x80202b39,25));
        return icon;
    }
    void navigation(){
        LinearLayout tabs=box(false);
        GradientDrawable glass=shape(CARD,32);
        glass.setStroke(dp(1),(ink&0xffffff)|0x20000000);
        tabs.setBackground(glass);tabs.setPadding(dp(6),dp(5),dp(6),dp(5));tabs.setElevation(dp(10));
        FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        bar.setMargins(dp(14),0,dp(14),dp(10));root.addView(tabs,bar);
        String[] titles={"Folders","Music","More"};
        int[] symbols={R.drawable.ic_folders,R.drawable.ic_music,R.drawable.ic_more};
        for(int i=0;i<3;i++){
            final int index=i;
            boolean active=i==(!folders?2:audioTab?1:0);
            LinearLayout tab=box(true);tab.setGravity(Gravity.CENTER);
            tab.setPadding(0,dp(6),0,dp(6));
            int tint=active?GREEN:GREY;
            if(active)tab.setBackground(shape((GREEN&0xffffff)|0x24000000,28));
            tab.addView(icon(symbols[i],tint),dp(24),dp(24));
            TextView name=label(titles[i],12,tint);name.setGravity(Gravity.CENTER);
            name.setTypeface(Typeface.DEFAULT,active?Typeface.BOLD:Typeface.NORMAL);tab.addView(name);
            tab.setSelected(active);tab.setContentDescription(titles[i]);
            tab.setOnClickListener(v->{folders=index!=2;audioTab=index==1;selected=null;home();});
            flex(tabs,tab);
        }
    }
    void libraryHeader(LinearLayout page){
        LinearLayout head=box(false);
        if(selected!=null){
            head.addView(action(R.drawable.ic_back,"Back to folders",v->{selected=null;home();}),dp(46),dp(46));
            head.addView(new Space(this),dp(10),1);
        }
        TextView title=label(selected!=null?new File(selected).getName():!folders?"More":audioTab?"Music":"Folders",26,ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        flex(head,title);
        if(folders){
            head.addView(action(R.drawable.ic_sort,"Sort library",v->new AlertDialog.Builder(this)
                .setTitle("Sort by name").setSingleChoiceItems(new String[]{"A to Z","Z to A"},enabled("ascending")?0:1,
                (d,i)->{prefs.edit().putBoolean("ascending",i==0).apply();d.dismiss();home();}).show()),dp(46),dp(46));
            head.addView(new Space(this),dp(8),1);
            head.addView(action(R.drawable.ic_refresh,"Rescan folders",v->home()),dp(46),dp(46));
        }
        page.addView(head);
    }
    void transport(){
        boolean running=video.isPlaying();
        if(play.getTag()!=null && play.getTag().equals(running))return;
        play.setTag(running);
        android.graphics.drawable.Drawable symbol=getDrawable(running?R.drawable.ic_pause:R.drawable.ic_play).mutate();
        symbol.setTint(DARK);symbol.setBounds(0,0,dp(30),dp(30));
        play.setText("");play.setPadding(dp(18),0,dp(18),0);
        play.setCompoundDrawables(symbol,null,null,null);
        play.setContentDescription(running?"Pause":"Play");
    }
    boolean folders=true;
    String selected;
    int generation;
    ExecutorService scanner=Executors.newSingleThreadExecutor();
    static class Clip {
        Uri uri;
        String title;long added;
        int duration;
        String artist;
        Clip(Cursor c,Uri base,boolean audio){
            uri=ContentUris.withAppendedId(base,c.getLong(0));
            title=c.getString(1);
            if(audio){
                if(c.getString(5)!=null && !c.getString(5).isEmpty())title=c.getString(5);
                artist=c.getString(6);
                if(artist==null || artist.equals("<unknown>"))artist="Unknown artist";
            }
            duration=c.getInt(2);added=c.getLong(4);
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
        if(code==8){
            prefs.edit().putBoolean("audioDenied",checkSelfPermission(audioPermission())!=0).apply();
            if(video==null && audioTab)home();
        }
        if(code==7){
            prefs.edit().putBoolean("denied",!readable()).apply();
            if(video==null)home();
        }
    }
    void browse(LinearLayout page){
        final boolean audio=audioTab;
        final Uri base=audio?android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI:android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        if(audio?checkSelfPermission(audioPermission())!=0:!readable()){
            ScrollView prompt=new ScrollView(this);page.addView(prompt);
            LinearLayout panel=box(true);prompt.addView(panel);
            panel.setPadding(0,dp(20),0,dp(10));
            panel.addView(label(audio?"Browse music by folder":"Browse videos by folder",21,ink));
            panel.addView(label(audio?"Allow music and audio access to see songs on this device.":"Allow video access to see videos on this device.",15,GREY));
            panel.addView(new Space(this),1,dp(18));
            panel.addView(button(audio?"Allow music access":"Allow video access",true,v->{if(audio)requestAudio();else requestVideos();}));
            panel.addView(new Space(this),1,dp(8));
            panel.addView(button("Choose files manually",false,v->{if(audio)pick(43,"audio/*");else pick(1,"video/*");}));
            return;
        }
        if(!audio && !fullAccess())page.addView(button("Manage selected videos",false,v->requestVideos()));
        TextView status=label(audio?"Finding music…":"Finding videos…",14,GREY);
        status.setPadding(0,dp(14),0,dp(14));
        page.addView(status);
        ListView list=new ListView(this);
        list.setDividerHeight(dp(6));
        page.addView(list);
        int token=generation;
        scanner.execute(()->{
            Map<String,List<Clip>> groups=new TreeMap<>(enabled("ascending")?Comparator.<String>naturalOrder():Comparator.<String>reverseOrder());
            boolean modern=Build.VERSION.SDK_INT>=29;
            Set<String> hidden=prefs.getStringSet("hidden",Collections.emptySet());
            String location=modern?"relative_path":"_data";
            String[] fields=audio?new String[]{"_id","_display_name","duration",location,"date_added","title","artist"}
                :new String[]{"_id","_display_name","duration",location,"date_added"};
            try(Cursor c=getContentResolver().query(base,fields,null,null,(audio?"title":"_display_name")+(enabled("ascending")?" ASC":" DESC"))){
                if(c==null)throw new IllegalStateException();
                while(c.moveToNext()){
                    String path=folder(c.getString(3));
                    if(!audio && hidden.contains(path))continue;
                    groups.computeIfAbsent(path,k->new ArrayList<>()).add(new Clip(c,base,audio));
                }
            }catch(RuntimeException ex){
                status.post(()->status.setText("Cannot read media. Check access in Android settings."));
                return;
            }
            runOnUiThread(()->{
                if(token!=generation || video!=null || isDestroyed())return;
                if(!groups.containsKey(selected==null?"":selected))selected=null;
                List<String> paths=new ArrayList<>(groups.keySet());
                List<Clip> files=selected==null?null:groups.get(selected);
                status.setText(paths.isEmpty()?(audio?"No indexed audio files found":"No accessible videos found"):
                    files==null?paths.size()+(paths.size()==1?" folder":" folders"):files.size()+(audio?" tracks":" videos"));
                list.setAdapter(new BaseAdapter(){
                    public int getCount(){return files==null?paths.size():files.size();}
                    public Object getItem(int i){return files==null?paths.get(i):files.get(i);}
                    public long getItemId(int i){return i;}
                    public View getView(int i,View old,ViewGroup parent){
                        LinearLayout card=box(false);
                        LinearLayout row=box(true);
                        if(audio || files==null && (!enabled("thumb") || !enabled("covers"))){
                            ImageView img=icon(files==null?R.drawable.ic_folders:R.drawable.ic_music,GREEN);
                            img.setPadding(dp(13),dp(13),dp(13),dp(13));
                            img.setBackground(shape((GREEN&0xffffff)|0x22000000,15));
                            card.addView(img,dp(52),dp(52));row.setPadding(dp(14),0,0,0);
                        }else if(enabled("thumb")){
                            Clip c=files==null?groups.get(paths.get(i)).get(0):files.get(i);
                            preview(card,c.uri);
                            row.setPadding(dp(12),0,0,0);
                        }
                        flex(card,row);
                        card.setBackground(shape(CARD,16));
                        card.setPadding(dp(10),dp(10),dp(10),dp(10));
                        if(files==null){
                            String path=paths.get(i);
                            TextView folderName=label(new File(path).getName(),17,ink);
                            folderName.setTypeface(Typeface.DEFAULT_BOLD);folderName.setSingleLine();folderName.setEllipsize(android.text.TextUtils.TruncateAt.END);
                            row.addView(folderName);
                            ImageView chevron=icon(R.drawable.ic_back,GREY);chevron.setRotation(180);
                            card.addView(chevron,dp(19),dp(19));
                            row.addView(label((enabled("paths")?path+"  ·  ":"")+groups.get(path).size()+(audio?" tracks":" videos"),13,GREY));
                        }else{
                            Clip clip=files.get(i);
                            int pos=enabled("resume")?prefs.getInt(clip.uri.toString(),0):0;
                            TextView title=label(clip.title,16,Color.WHITE);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(title);
                            String badge=enabled("lastMark") && clip.uri.toString().equals(prefs.getString("lastUri",""))?"LAST PLAYED  ·  ":
                                enabled("newMark") && clip.added>System.currentTimeMillis()/1000-604800?"NEW  ·  ":"";
                            if(audio)row.addView(label(clip.artist+"  ·  "+time(clip.duration),13,GREY));
                            else row.addView(label(badge+(pos>0?"Resume "+time(pos)+"  /  ":"")+time(clip.duration),14,GREEN));
                        }
                        return card;
                    }
                });
                list.setOnItemClickListener((parent,row,i,id)->{
                    if(files==null){selected=paths.get(i);home();}
                    else {
                        if(audio){
                            queue.clear();songNames.clear();
                            for(Clip song:files){queue.add(song.uri);songNames.put(song.uri,song.title);}
                            music=true;
                        }
                        open(files.get(i).uri);
                    }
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
        catch(Exception ex){return "1.6";}
    }
    Bounds bounds=new Bounds();
    FrameLayout viewport;
    void positionVideo(){
        int w=viewport.getWidth(),h=viewport.getHeight();
        int vw=video.getMeasuredWidth(),vh=video.getMeasuredHeight();
        if(player!=null){
            VideoSize size=player.getVideoSize();int a=Math.round(size.width*size.pixelWidthHeightRatio),b=size.height;
            if(a>0 && b>0){
                boolean rotated=size.unappliedRotationDegrees%180!=0;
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
                    if(action==2 && enabled("rememberLight") && enabled("light"))prefs.edit().putFloat("lightValue",getWindow().getAttributes().screenBrightness).apply();
                    if(holding){holding=false;player.setPlaybackSpeed(beforeHold);action=0;}
                    if(action==1 && enabled("seekSwipe") && type==MotionEvent.ACTION_UP)video.seekTo(target);
                    action=0;
                }else if(e.getPointerCount()==2){
                    action=4;if(music || !enabled("pinch") && !enabled("pan"))return true;
                    float cx=(e.getX(0)+e.getX(1)-w)/2,cy=(e.getY(0)+e.getY(1)-h)/2;
                    float distance=(float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));
                    if(type==MotionEvent.ACTION_MOVE && span>1){
                        float before=zoom;
                        if(enabled("pinch"))zoom=Math.max(mode==1 || mode==2?1f:.25f,Math.min(4f,zoom*distance/span));
                        offsetX=(enabled("pan")?cx:lastX)+(offsetX-lastX)*zoom/before;
                        offsetY=(enabled("pan")?cy:lastY)+(offsetY-lastY)*zoom/before;
                        transform();hint(Math.round(zoom*100)+"%");
                    }
                    lastX=cx;lastY=cy;span=distance;
                }else if(type==MotionEvent.ACTION_MOVE && action!=4){
                    float dx=e.getX()-x,dy=y-e.getY();
                    if(action==0 && Math.hypot(dx,dy)>dp(12))
                        action=Math.abs(dx)>Math.abs(dy)?1:x<w/2?2:3;
                    if(action==1 && enabled("seekSwipe")){
                        int duration=video.getDuration();
                        target=Math.max(0,Math.min(duration,initial+Math.round(dx/w*sensitivity("seekSense")*Math.min(duration,120000))));
                        hint(time(target)+" / "+time(duration));
                    }else if(action==2 && enabled("light")){
                        WindowManager.LayoutParams attrs=getWindow().getAttributes();
                        attrs.screenBrightness=Math.max(.02f,Math.min(1f,light+dy/h*sensitivity("lightSense")));
                        getWindow().setAttributes(attrs);

                        hint("Brightness  "+Math.round(attrs.screenBrightness*100)+"%");
                    }else if(action==3 && enabled("volume")){
                        int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                        int value=Math.max(0,Math.min(max,volume+Math.round(max*dy/h*sensitivity("volumeSense"))));
                        try{audio.setStreamVolume(AudioManager.STREAM_MUSIC,value,enabled("panel")?1:0);}
                        catch(SecurityException ignored){}
                        hint("Volume  "+audio.getStreamVolume(AudioManager.STREAM_MUSIC)+" / "+max);
                    }
                }
                return true;
            }
        });
    }
    final String[] speeds={"0.5","0.75","1","1.25","1.5","2"};
    final String[] languages={"Automatic","English","Hindi","Malayalam","Tamil","Telugu","Arabic","Spanish","French","German","Japanese","Korean","Chinese","Portuguese","Russian","Bengali","Urdu","Kannada","Marathi","Indonesian"};
    final String[] codes={null,"en","hi","ml","ta","te","ar","es","fr","de","ja","ko","zh","pt","ru","bn","ur","kn","mr","id"};
    final String[] encodings={"UTF-8","UTF-16","windows-1252","ISO-8859-1","windows-1256","Shift_JIS"};
    final String[] levels={"Low","Normal","High","Very high"};
    int step(){return new int[]{5,10,15,30,60}[num("step",1)];}
    float sensitivity(String key){return new float[]{.5f,1f,1.5f,2f}[num(key,1)];}
    int num(String key,int def){return prefs.getInt(key,def);}
    boolean music,holding,pausedByApp;
    float beforeHold;
    Map<Uri,String> songNames=new HashMap<>();
    String songName(Uri uri){return songNames.containsKey(uri)?songNames.get(uri):name(uri);}
    List<Uri> queue=new ArrayList<>();
    SubtitleView captions;
    TextView nowTitle;
    android.media.audiofx.LoudnessEnhancer enhancer;
    boolean background(){return enabled(music?"musicBg":"background");}
    class Screen extends SurfaceView {
        Screen(){super(Main.this);}
        int getDuration(){return player==null?0:(int)Math.max(0,player.getDuration());}
        int getCurrentPosition(){return player==null?0:(int)player.getCurrentPosition();}
        boolean isPlaying(){return player!=null && player.getPlayWhenReady() && player.getPlaybackState()!=Player.STATE_ENDED;}
        void start(){if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);player.play();}
        void pause(){if(player!=null)player.pause();}
        void seekTo(int n){if(player!=null)player.seekTo(n);}
        void stopPlayback(){
            ExoPlayer old=player;player=null;
            if(old!=null)old.release();
            if(enhancer!=null){enhancer.release();enhancer=null;}
            PlaybackService.active=null;
            stopService(new Intent(Main.this,PlaybackService.class));
        }
    }
    void captions(){
        captions=new SubtitleView(this);
        root.addView(captions,new FrameLayout.LayoutParams(-1,-1));
        captions.setApplyEmbeddedStyles(enabled("styles"));
        captions.setBottomPaddingFraction(new float[]{.04f,.1f,.2f,.3f}[num("position",1)]);
        if(enabled("systemStyle")){
            captions.setUserDefaultStyle();captions.setUserDefaultTextSize();
        }else{
            Typeface font=Typeface.create(new String[]{"sans-serif","serif","monospace"}[num("font",0)],enabled("bold")?1:0);
            captions.setStyle(new CaptionStyleCompat(Color.WHITE,enabled("subBg")?0xb0000000:0,
                0,CaptionStyleCompat.EDGE_TYPE_OUTLINE,Color.BLACK,font));
            captions.setFixedTextSize(android.util.TypedValue.COMPLEX_UNIT_SP,new int[]{14,18,22,28,34}[num("textSize",1)]);
        }
    }
    void applyBoost(int id){
        if(enhancer!=null){enhancer.release();enhancer=null;}
        if(id<=0 || num("boost",0)==0)return;
        try{
            enhancer=new android.media.audiofx.LoudnessEnhancer(id);
            enhancer.setTargetGain(num("boost",0)*300);enhancer.setEnabled(true);
        }catch(RuntimeException e){hint("Boost unavailable on this output");}
    }
    void tracks(){
        if(player==null)return;
        List<String> rows=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        for(Tracks.Group group:player.getCurrentTracks().getGroups()){
            int type=group.getType();
            if(type!=C.TRACK_TYPE_AUDIO && type!=C.TRACK_TYPE_TEXT)continue;
            for(int i=0;i<group.length;i++){
                if(!group.isTrackSupported(i))continue;
                final int track=i;
                androidx.media3.common.Format format=group.getTrackFormat(i);
                rows.add((group.isTrackSelected(i)?"✓  ":"")+(type==1?"Audio":"Subtitle")+" · "+
                    (format.label!=null?format.label:format.language!=null?format.language:"Track "+(i+1)));
                actions.add(()->{
                    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(type,false).setOverrideForType(new TrackSelectionOverride(group.getMediaTrackGroup(),track)).build());
                    if(enabled("remember"))prefs.edit().putInt("track"+type+current,trackIndex(group,track)).apply();
                });
            }
        }
        rows.add("Subtitles off");actions.add(()->{
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon().setTrackTypeDisabled(3,true).build());
            if(enabled("remember"))prefs.edit().putInt("track3"+current,-1).apply();
        });
        if(!music){
            rows.add("Open SRT or WebVTT file");actions.add(()->pick(44,"*/*"));
        }
        new AlertDialog.Builder(this).setTitle("Tracks").setItems(rows.toArray(new String[0]),(d,i)->{
            if(player!=null)actions.get(i).run();
        }).show();
    }
    int trackIndex(Tracks.Group selected,int index){
        for(Tracks.Group g:player.getCurrentTracks().getGroups()){
            if(g.equals(selected))break;
            if(g.getType()==selected.getType())index+=g.length;
        }
        return index;
    }
    void restoreTracks(Tracks tracks){
        if(!enabled("remember"))return;
        for(int type:new int[]{1,3}){
            int n=num("track"+type+current,-2);
            if(n<0)continue;
            for(Tracks.Group group:tracks.getGroups()){
                if(group.getType()!=type)continue;
                if(n<group.length){
                    if(group.isTrackSupported(n) && !group.isTrackSelected(n))
                        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                            .setTrackTypeDisabled(type,false).setOverrideForType(new TrackSelectionOverride(group.getMediaTrackGroup(),n)).build());
                    break;
                }
                n-=group.length;
            }
        }
    }
    void external(Uri uri){
        ExoPlayer owner=player;
        String mime=name(uri).toLowerCase(Locale.ROOT).endsWith(".vtt")?"text/vtt":"application/x-subrip";
        scanner.execute(()->{
            try{
                String text=read(uri,encodings[num("encoding",0)],4000000);
                File file=File.createTempFile("caption", ".txt",getCacheDir());
                try(FileOutputStream out=new FileOutputStream(file)){out.write(text.getBytes("UTF-8"));}
                runOnUiThread(()->{
                    if(owner!=player || owner==null)return;
                    MediaItem.SubtitleConfiguration sub=new MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                        .setMimeType(mime).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).setLabel("External").build();
                    prefs.edit().remove("track3"+current).apply();
                    owner.setTrackSelectionParameters(owner.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(3,false).clearOverridesOfType(3).setPreferredTextLanguage(null).build());
                    owner.setMediaItem(new MediaItem.Builder().setUri(current).setSubtitleConfigurations(Collections.singletonList(sub)).build(),owner.getCurrentPosition());
                    owner.prepare();
                });
            }catch(Exception e){toast("Cannot load subtitles");}
        });
    }
    void begin(){
        DefaultTrackSelector selector=new DefaultTrackSelector(this);
        selector.setParameters(selector.buildUponParameters()
            .setTunnelingEnabled(!music && enabled("tunnel"))
            .setPreferredAudioLanguage(codes[num("audioLang",0)])
            .setPreferredTextLanguage(codes[num("subLang",0)])
            .setTrackTypeDisabled(3,!enabled("subs") || enabled("remember") && num("track3"+current,-2)==-1));
        ExoPlayer owner=new ExoPlayer.Builder(this,new StereoOutput(this,num("balance",0))).setTrackSelector(selector)
            .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,enabled("focus"))
            .setHandleAudioBecomingNoisy(enabled("disconnect")).build();
        player=owner;
        owner.setVideoSurfaceView(video);
        owner.setVolume(enabled("sound")?1:0);
        owner.setWakeMode(C.WAKE_MODE_LOCAL);
        owner.setPlaybackSpeed(Float.parseFloat(speeds[num(music?"musicSpeed":"speed",2)]));
        owner.addListener(new Player.Listener(){
            public void onAudioSessionIdChanged(int id){if(owner==player)applyBoost(id);}
            public void onTracksChanged(Tracks tracks){if(owner==player)restoreTracks(tracks);}
            public void onCues(androidx.media3.common.text.CueGroup cues){if(owner==player)captions.setCues(cues.cues);}
            public void onVideoSizeChanged(VideoSize size){
                if(owner!=player || music)return;
                int orientation=num("orientation",0);
                if(orientation==3)orientation=size.width>size.height?1:2;
                if(orientation!=0)setRequestedOrientation(orientation==1?6:7);
                viewport.requestLayout();
            }
            public void onMediaMetadataChanged(androidx.media3.common.MediaMetadata meta){
                if(owner==player && music)albumArt(meta.artworkData);
            }
            public void onMediaItemTransition(MediaItem item,int reason){
                if(owner!=player || item==null || !music || queue.isEmpty())return;
                current=queue.get(owner.getCurrentMediaItemIndex());
                nowTitle.setText(songName(current));
                if(cover!=null){cover.setImageResource(R.drawable.ic_music);cover.setColorFilter(GREEN);}
                if(art!=null)art.setText((owner.getCurrentMediaItemIndex()+1)+" / "+queue.size()+"\n"+songName(current));
            }
            public void onIsPlayingChanged(boolean playing){
                if(owner!=player)return;
                root.setKeepScreenOn(playing && !music);
                if(playing){
                    record();
                    if(background()){
                        PlaybackService.active=owner;
                        try{startForegroundService(new Intent(Main.this,PlaybackService.class));}
                        catch(RuntimeException e){hint("Background service unavailable");}
                    }
                }else if(!owner.getPlayWhenReady() || owner.getPlaybackState()==Player.STATE_ENDED)
                    stopService(new Intent(Main.this,PlaybackService.class));
            }
            public void onPlaybackStateChanged(int state){
                if(owner!=player)return;
                if(state==Player.STATE_READY){seek.setMax(video.getDuration());refresh();}
                if(state==Player.STATE_ENDED){
                    prefs.edit().remove(current.toString()).apply();
                    controls.setVisibility(0);refresh();
                }
            }
            public void onPlayerError(PlaybackException error){
                if(owner!=player)return;
                toast("Playback failed · "+error.getErrorCodeName());home();
            }
        });
        if(music){
            List<MediaItem> songs=new ArrayList<>();
            for(Uri u:queue)songs.add(MediaItem.fromUri(u));
            owner.setMediaItems(songs,Math.max(0,queue.indexOf(current)),0);
            owner.setRepeatMode(num("repeat",0));
            owner.setShuffleModeEnabled(enabled("shuffle"));
        }else owner.setMediaItem(MediaItem.fromUri(current));
        if(resume>0)owner.seekTo(resume);
        owner.prepare();
        if(start)owner.play();
        tick.run();
    }
    TextView art;
    ImageView cover;
    void albumArt(byte[] data){
        if(data==null || cover==null)return;
        ImageView target=cover;
        Uri track=current;
        previews.execute(()->{
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(data,0,data.length,options);
            if(options.outWidth<=0 || options.outHeight<=0)return;
            options.inSampleSize=1;
            while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>768)options.inSampleSize*=2;
            options.inJustDecodeBounds=false;
            Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length,options);
            if(bitmap!=null)runOnUiThread(()->{
                if(target==cover && track.equals(current)){
                    target.clearColorFilter();target.setImageBitmap(bitmap);
                }
            });
        });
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
        palette();
        if(video!=null){save(); video.stopPlayback();}
        root.setKeepScreenOn(false);holding=false;pausedByApp=false;music=false;art=null;cover=null;root.setOnTouchListener(null);dragging=false;video=null; current=null; player=null;
        handler.removeCallbacksAndMessages(null);
        screen=-2;immersive(false);
        root.removeAllViews(); root.setBackgroundColor(DARK);
        LinearLayout page=box(true); page.setGravity(Gravity.TOP);
        page.setPadding(dp(20),dp(16),dp(20),dp(82)); root.addView(page);
        libraryHeader(page);navigation();
        if(folders)browse(page);
        else{
            ScrollView scroll=new ScrollView(this);page.addView(scroll);
            LinearLayout menu=box(true);scroll.addView(menu);
            group(menu,"Library");
            entry(menu,"Watch history","Continue watching recent videos",()->settings(11));
            entry(menu,"Choose audio files","Build a custom queue",()->pick(43,"audio/*"));
            group(menu,"Preferences");
            entry(menu,"Settings","Appearance, playback and media access",()->settings(-1));
            entry(menu,"About Luma","Version "+installed()+" · Check for updates",()->settings(7));
        }
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null)return;
        Uri u=data.getData();
        if(request==43){
            queue.clear();songNames.clear();
            ClipData clips=data.getClipData();
            if(clips!=null){for(int i=0;i<clips.getItemCount();i++)queue.add(clips.getItemAt(i).getUri());}
            else if(u!=null)queue.add(u);
            if(!queue.isEmpty()){music=true;open(queue.get(0));}
        }else if(u!=null){
            if(request==1){
                try{getContentResolver().takePersistableUriPermission(u,1);}catch(Exception ignored){}
                open(u);
            }else if(request==41 || request==42)transfer(u,request==41);
            else if(request==44 && player!=null)external(u);
        }
    }
    final Map<String,Integer> schema=new LinkedHashMap<>();
    void schema(){
        for(String key:("soft ascending auto double seekSwipe light volume pinch sound subs resume startup thumb large paths covers "+
            "lastMark newMark history material pip remember focus disconnect panel pan longPress styles").split(" "))schema.put(key,-1);
        for(String key:"mint tunnel background rememberLight shuffle bold systemStyle subBg".split(" "))schema.put(key,-2);
        schema.put("musicBg",-1);
        for(String item:("theme:4 size:4 orientation:4 timeout:4 speed:6 musicSpeed:6 repeat:3 boost:4 balance:3 "+
            "seekSense:4 lightSense:4 volumeSense:4 step:5 audioLang:20 subLang:20 encoding:6 font:3 textSize:5 position:4 generation:3 frame:6").split(" ")){
            String[] kv=item.split(":");schema.put(kv[0],Integer.parseInt(kv[1]));
        }
    }
    boolean enabled(String k){return prefs.getBoolean(k,schema.getOrDefault(k,-1)==-1);}
    void toast(String msg){runOnUiThread(()->Toast.makeText(this,msg,Toast.LENGTH_LONG).show());}
    int ink=Color.WHITE;
    void palette(){
        int theme=num("theme",0);
        boolean light=theme==2 || theme==3 && (getResources().getConfiguration().uiMode&48)==16;
        DARK=light?0xfff2f6f3:theme==1?Color.BLACK:0xff0d121b;
        CARD=light?0xffffffff:0xff192231;
        ink=light?0xff17251b:Color.WHITE;
        GREY=light?0xff51605a:0xffbdc7bf;
        GREEN=prefs.getBoolean("mint",false)?(light?0xff186639:0xffbafa91):(light?0xff145bae:0xff58b8ff);

    }
    void pick(int code,String type){
        Intent intent=new Intent(code==41?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(type);
        if(code==41)intent.putExtra(Intent.EXTRA_TITLE,"Luma-settings.json");
        if(code==43)intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        startActivityForResult(intent,code);
    }
    String read(Uri uri,String charset,int limit)throws Exception{
        try(Reader input=new InputStreamReader(getContentResolver().openInputStream(uri),charset)){
            char[] chunk=new char[4096];StringBuilder data=new StringBuilder();
            int n;while((n=input.read(chunk))!=-1){
                if(data.length()+n>limit)throw new IOException();
                data.append(chunk,0,n);
            }
            return data.toString();
        }
    }
    void transfer(Uri uri,boolean export){
        scanner.execute(()->{
            try{
                if(export){
                    JSONObject data=new JSONObject();data.put("luma",1);
                    Map<String,?> values=prefs.getAll();
                    for(String k:schema.keySet())if(values.containsKey(k))data.put(k,values.get(k));
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        out.write(data.toString(2).getBytes("UTF-8"));
                    }
                    toast("Settings exported");
                }else{
                    JSONObject data=new JSONObject(read(uri,"UTF-8",65536));
                    if(data.optInt("luma")!=1)throw new IOException();
                    SharedPreferences.Editor edit=prefs.edit();
                    for(String k:schema.keySet()){
                        edit.remove(k);
                        if(!data.has(k))continue;
                        Object value=data.get(k);
                        int bound=schema.get(k);
                        if(bound<0 && value instanceof Boolean)edit.putBoolean(k,(Boolean)value);
                        else if(value instanceof Integer && (Integer)value>=0 && (Integer)value<bound)edit.putInt(k,(Integer)value);
                        else throw new IOException();
                    }
                    runOnUiThread(()->{
                        if(isDestroyed() || isFinishing())return;
                        new AlertDialog.Builder(this).setMessage("Replace current settings with this backup?")
                            .setNegativeButton("Cancel",null).setPositiveButton("Import",(d,i)->{
                                edit.apply();cache.evictAll();settings(6);
                            }).show();
                    });
                }
            }catch(Exception e){toast(export?"Could not export settings":"Invalid or unreadable settings file");}
        });
    }
    void record(){
        if(music)return;
        SharedPreferences.Editor edit=prefs.edit().putString("lastUri",current.toString());
        if(enabled("history")){
            JSONArray old=history(),next=new JSONArray();
            next.put(current.toString());
            for(int i=0;i<old.length() && next.length()<100;i++)
                if(!current.toString().equals(old.optString(i)))next.put(old.optString(i));
            edit.putString("recent",next.toString()).putString("title"+current,nowTitle.getText().toString().trim());
        }
        edit.apply();
    }
    JSONArray history(){
        try{return new JSONArray(prefs.getString("recent","[]"));}catch(Exception e){return new JSONArray();}
    }
    void historyPage(LinearLayout page){
        JSONArray items=history();
        if(items.length()==0)page.addView(label("No recent videos",16,GREY));
        for(int i=0;i<items.length();i++){
            Uri u=Uri.parse(items.optString(i));
            entry(page,prefs.getString("title"+u,"Video"),time(prefs.getInt(u.toString(),0)),()->open(u));
        }
    }
    void manage(){
        if(!readable()){requestVideos();return;}
        scanner.execute(()->{
            Set<String> paths=new TreeSet<>();
            try(Cursor c=getContentResolver().query(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                new String[]{Build.VERSION.SDK_INT>=29?"relative_path":"_data"},null,null,null)){
                while(c.moveToNext())paths.add(folder(c.getString(0)));
            }catch(Exception e){toast("Cannot scan folders");return;}
            runOnUiThread(()->{
                if(isDestroyed() || isFinishing())return;
                if(paths.isEmpty()){toast("No accessible video folders");return;}
                Set<String> skip=new HashSet<>(prefs.getStringSet("hidden",Collections.emptySet()));
                String[] all=paths.toArray(new String[0]);boolean[] checked=new boolean[all.length];
                for(int i=0;i<all.length;i++)checked[i]=!skip.contains(all[i]);
                new AlertDialog.Builder(this).setTitle("Folders to scan")
                    .setMultiChoiceItems(all,checked,(d,i,on)->{if(on)skip.remove(all[i]);else skip.add(all[i]);})
                    .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,i)->prefs.edit().putStringSet("hidden",skip).apply()).show();
            });
        });
    }
    String folder(String path){
        if(Build.VERSION.SDK_INT<29 && path!=null)path=new File(path).getParent();
        return path==null || path.isEmpty()?"Other":path;
    }
    void group(LinearLayout page,String title){
        TextView heading=label(title,15,GREEN);heading.setPadding(dp(6),dp(16),0,dp(10));page.addView(heading);
    }
    void clearCache(){cache.evictAll();toast("Thumbnail cache cleared");}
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
                    if(frame==null){
                        MediaMetadataRetriever r=new MediaMetadataRetriever();
                        try{
                            r.setDataSource(this,uri);
                            long duration=Long.parseLong(r.extractMetadata(9));
                            int method=num("generation",2);
                            int requested=new int[]{5,10,25,50,75,90}[num("frame",1)];
                            int best=-1;
                            for(int pct:method==2?new int[]{requested,40,70}:new int[]{method==0?0:requested}){
                                long us=duration*pct*10;
                                Bitmap candidate;
                                if(Build.VERSION.SDK_INT>=27)candidate=r.getScaledFrameAtTime(us,3,336,190);
                                else{
                                    Bitmap full=r.getFrameAtTime(us,3);
                                    if(full==null)continue;
                                    candidate=Bitmap.createScaledBitmap(full,336,190,true);
                                }
                                if(candidate==null)continue;
                                int score=0;
                                for(int x=0;x<candidate.getWidth();x+=16)for(int y=0;y<candidate.getHeight();y+=16){
                                    int c=Color.green(candidate.getPixel(x,y));if(c>25 && c<235)score++;
                                }
                                if(score>best){best=score;frame=candidate;}
                                if(score>150)break;
                            }
                        }finally{r.release();}
                    }
                }catch(Exception ignored){}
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
    String[] sections={"Appearance","Media library","Player","Gestures","Audio","Subtitle","General","About","Thumbnails","Folders","Music player","Watch history"};
    String[] summaries={"Color and contrast","Folders, previews and sorting","Video size, rotation and controls",
        "Seek, volume, brightness and zoom","Sound and channel balance","Embedded tracks and captions",
        "Playback history and startup","Version and updates","Preview images and size","Paths and folder covers","Queue, shuffle, repeat and background play","Recent videos"};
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
        sw.setText(text);sw.setTextSize(16);sw.setTextColor(ink);
        sw.setBackground(shape(CARD,16));sw.setPadding(dp(16),dp(16),dp(16),dp(16));
        sw.setChecked(enabled(key));
        sw.setOnCheckedChangeListener((v,on)->{
            prefs.edit().putBoolean(key,on).apply();
            if(key.equals("mint"))settings(screen);
            if(key.equals("thumb") && !on)cache.evictAll();
        });
        page.addView(sw);page.addView(new Space(this),1,dp(7));
    }
    void choice(LinearLayout page,String name,String key,int fallback,String... options){
        int idx=prefs.getInt(key,fallback);
        entry(page,name,options[idx],()->new AlertDialog.Builder(this).setTitle(name)
            .setSingleChoiceItems(options,idx,(d,i)->{
                prefs.edit().putInt(key,i).apply();cache.evictAll();d.dismiss();settings(screen);
            }).show());
    }
    void settingsBack(){
        if(screen==-1)home();
        else settings(screen==10?-1:screen>=8?1:-1);
    }
    void settings(int index){
        int previousY=screen==index && root.getChildCount()>0 ? root.getChildAt(0).getScrollY():0;
        screen=index;
        palette();
        root.removeAllViews();root.setBackgroundColor(DARK);
        ScrollView scroll=new ScrollView(this);root.addView(scroll);scroll.post(()->scroll.scrollTo(0,previousY));
        LinearLayout page=box(true);scroll.addView(page);
        page.setPadding(dp(18),dp(18),dp(18),dp(30));
        page.addView(button(index<0?"‹  More":index>=8 && index!=10?"‹  Media library":"‹  Settings",false,v->settingsBack()),-2,-2);
        TextView header=label(index<0?"Settings":sections[index],30,GREEN);
        header.setPadding(0,dp(18),0,dp(20));page.addView(header);
        switch(index){
            case -1:
                for(int target:new int[]{0,1,2,3,4,10,5,6,7})
                    entry(page,sections[target],summaries[target],()->settings(target));
                break;
            case 0:
                choice(page,"Theme","theme",0,"Dark","AMOLED black","Light","Follow system");
                option(page,"Green accent (off for blue)","mint");break;
            case 1:
                option(page,"Mark last played media","lastMark");
                option(page,"Mark newly added media as new · 7 days","newMark");
                option(page,"Sort A–Z (off for Z–A)","ascending");
                group(page,"Scan");
                entry(page,"Manage folders","Choose which video folders to include",this::manage);
                entry(page,sections[9],summaries[9],()->settings(9));
                entry(page,"Video access","Manage Android permissions",()->startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
                group(page,"History");
                option(page,"Save watch history","history");
                entry(page,"Watch history","Recently played videos",()->settings(11));
                group(page,"Thumbnails");
                entry(page,"Thumbnail generation","First frame, frame at position or hybrid smart",()->settings(8));break;
            case 2:
                group(page,"Interface");
                option(page,"Material You controls","material");
                choice(page,"Controller timeout","timeout",1,"2 seconds","3.5 seconds","6 seconds","Never");
                choice(page,"Default video size","size",1,sizes);
                group(page,"Playback");
                option(page,"Resume playback","resume");
                choice(page,"Default playback speed","speed",2,speeds);
                option(page,"Auto play","auto");
                option(page,"Tunneled playback on supported devices","tunnel");
                option(page,"Picture-in-picture button","pip");
                option(page,"Background play","background");
                option(page,"Remember brightness level","rememberLight");
                option(page,"Remember audio and subtitle selections","remember");
                choice(page,"Player screen orientation","orientation",0,"Follow device","Landscape","Portrait","Match video");break;
            case 3:
                option(page,"Seek gesture","seekSwipe");choice(page,"Seek sensitivity","seekSense",1,levels);
                option(page,"Brightness gesture","light");choice(page,"Brightness sensitivity","lightSense",1,levels);
                option(page,"Volume gesture","volume");choice(page,"Volume sensitivity","volumeSense",1,levels);
                option(page,"Zoom gesture","pinch");option(page,"Two-finger pan","pan");
                option(page,"Double-tap to skip","double");option(page,"Long press for 2× speed","longPress");
                choice(page,"Seek increment","step",1,"5 seconds","10 seconds","15 seconds","30 seconds","60 seconds");break;
            case 4:
                option(page,"Play sound","sound");
                choice(page,"Preferred audio language","audioLang",0,languages);
                option(page,"Require audio focus","focus");
                option(page,"Pause on headphone disconnect","disconnect");
                option(page,"Show system volume panel","panel");
                choice(page,"Stereo balance","balance",0,"Center","Left only","Right only");
                choice(page,"Volume boost","boost",0,"Off","+3 dB","+6 dB","+9 dB");
                page.addView(label("Boost may distort audio. Start with low volume.",14,GREY));break;
            case 10:
                entry(page,"Play music","Choose one or more audio files",()->pick(43,"audio/*"));
                option(page,"Shuffle queue","shuffle");
                choice(page,"Repeat","repeat",0,"Off","One song","All songs");
                choice(page,"Music speed","musicSpeed",2,speeds);
                option(page,"Play music in background","musicBg");
                entry(page,"Audio output","Focus, disconnect, volume and boost",()->settings(4));break;
            case 5:
                option(page,"Allow automatic embedded subtitles","subs");
                choice(page,"Preferred subtitle language","subLang",0,languages);
                choice(page,"External subtitle text encoding","encoding",0,encodings);
                option(page,"Use system caption style","systemStyle");
                entry(page,"Android caption settings","System text size and color",()->{
                    try{startActivity(new Intent(android.provider.Settings.ACTION_CAPTIONING_SETTINGS));}
                    catch(ActivityNotFoundException ex){toast("Open Android accessibility settings");}
                });
                group(page,"Custom style · turn off system style to use");
                choice(page,"Subtitle font","font",0,"Sans serif","Serif","Monospace");
                option(page,"Bold subtitle text","bold");
                choice(page,"Subtitle text size","textSize",1,"14 sp","18 sp","22 sp","28 sp","34 sp");
                option(page,"Subtitle background","subBg");
                option(page,"Use embedded styles","styles");
                choice(page,"Subtitle position","position",1,"Low","Default","Raised","High");
                entry(page,"Reset subtitle position","Restore default height",()->{prefs.edit().remove("position").apply();settings(5);});break;
            case 6:
                option(page,"Open Folders at startup (off for More)","startup");
                entry(page,"Export settings","Save preferences to JSON",()->pick(41,"application/json"));
                entry(page,"Import settings","Choose a Luma backup",()->pick(42,"*/*"));
                entry(page,"Delete thumbnail cache","Clear previews from memory",this::clearCache);
                entry(page,"Clear playback history","Remove saved positions and watched titles",()->new AlertDialog.Builder(this)
                    .setMessage("Clear your watch history and saved positions?").setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{
                        SharedPreferences.Editor edit=prefs.edit().remove("recent").remove("lastUri");
                        for(String key:prefs.getAll().keySet())if(key.startsWith("content://") || key.startsWith("titlecontent:"))edit.remove(key);
                        edit.apply();toast("History cleared");
                    }).show());
                entry(page,"Reset settings","Keep watch history and files",()->new AlertDialog.Builder(this)
                    .setMessage("Restore default settings and show all accessible folders?").setNegativeButton("Cancel",null)
                    .setPositiveButton("Reset",(d,i)->{
                        SharedPreferences.Editor edit=prefs.edit().remove("hidden").remove("lightValue");
                        for(String k:schema.keySet())edit.remove(k);
                        for(String k:prefs.getAll().keySet())if(k.startsWith("track"))edit.remove(k);
                        edit.apply();cache.evictAll();settings(6);
                    }).show());break;
            case 7:
                page.addView(label("Luma "+installed()+" Preview\n",18,ink));
                entry(page,"Check for updates","Check GitHub for a newer preview",this::checkUpdate);
                group(page,"Donation");break;
            case 8:
                option(page,"Video thumbnails","thumb");option(page,"Large previews","large");
                choice(page,"Thumbnail generation","generation",2,"First frame","Frame at position","Hybrid smart");
                choice(page,"Frame position","frame",1,"5%","10%","25%","50%","75%","90%");
                entry(page,"Clear thumbnail cache","Release previews stored in memory",this::clearCache);break;
            case 9:option(page,"Show folder paths","paths");option(page,"Show folder covers","covers");break;
            case 11:historyPage(page);break;
        }
    }
    String time(int ms){
        int s=Math.max(ms,0)/1000;
        return (s>=3600?s/3600+":":"")+String.format("%02d:%02d",s/60%60,s%60);
    }
    void save(){
        if(video!=null && player!=null){
            resume=video.getCurrentPosition();
            if(!music && player.getPlaybackState()!=Player.STATE_ENDED && enabled("resume"))prefs.edit().putInt(current.toString(),resume).apply();
        }
    }
    Runnable hide=()->{if(!music && video!=null && video.isPlaying()&&!dragging)controls.setVisibility(View.GONE);};
    void refresh(){
        transport();
        handler.removeCallbacks(hide); int timeout=prefs.getInt("timeout",1);if(timeout<3)handler.postDelayed(hide,new int[]{2000,3500,6000}[timeout]);
    }
    Runnable tick=new Runnable(){
        public void run(){
            if(video==null)return;
            if(!dragging && player!=null){
                seek.setProgress(video.getCurrentPosition());
                displayTime(video.getCurrentPosition());
                transport();
            }
            handler.postDelayed(this,500);
        }
    };
    void open(Uri uri){
        current=uri; resume=!music && enabled("resume")?prefs.getInt(uri.toString(),0):0;start=music || enabled("auto");
        if(enabled("rememberLight")){
            WindowManager.LayoutParams lp=getWindow().getAttributes();lp.screenBrightness=prefs.getFloat("lightValue",-1);getWindow().setAttributes(lp);
        }
        DARK=0xff0d121b;CARD=0xff192231;GREY=0xffbdc7bf;GREEN=prefs.getBoolean("mint",false)?0xffbafa91:0xff58b8ff;
        if(enabled("material") && Build.VERSION.SDK_INT>=31){
            GREEN=getColor(android.R.color.system_accent1_200);
            CARD=getColor(android.R.color.system_neutral1_800);
        }
        root.removeAllViews();root.setBackgroundColor(Color.BLACK);
        immersive(true);
        viewport=new FrameLayout(this){
            protected void onLayout(boolean changed,int l,int t,int r,int b){
                if(this==viewport && video!=null)positionVideo();
            }
        };
        root.addView(viewport,new FrameLayout.LayoutParams(-1,-1));
        video=new Screen();
        viewport.addView(video,new FrameLayout.LayoutParams(-1,-1));
        if(music){
            root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff106caf,0xff152c46,0xff090e19}));
            video.setVisibility(View.INVISIBLE);
        }
        captions();
        View surface=new View(this);
        root.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        controls=box(true);controls.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xb0000000,0x12000000,0xc0000000}));
        controls.setPadding(dp(12),dp(8),dp(12),dp(10));root.addView(controls);
        LinearLayout top=box(false);controls.addView(top);
        top.addView(action(R.drawable.ic_back,"Back to library",v->home()),dp(46),dp(46));
        TextView title=label("   "+name(uri),16,Color.WHITE);nowTitle=title;title.setSingleLine();flex(top,title);
        top.addView(button("Tracks",false,v->tracks()));
        if(!music && enabled("pip") && getPackageManager().hasSystemFeature("android.software.picture_in_picture"))
            top.addView(button("PiP",false,v->{
                try{if(player!=null)enterPictureInPictureMode(new PictureInPictureParams.Builder().build());}
                catch(Exception e){Toast.makeText(this,"Picture-in-picture unavailable",0).show();}
            }));
        if(music){
            cover=icon(R.drawable.ic_music,GREEN);
            cover.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cover.setPadding(dp(22),dp(12),dp(22),dp(12));
            controls.addView(cover,new LinearLayout.LayoutParams(-1,0,1));
            art=label(songName(uri),18,Color.WHITE);art.setGravity(Gravity.CENTER);
            art.setMaxLines(2);art.setEllipsize(android.text.TextUtils.TruncateAt.END);
            art.setPadding(0,0,0,dp(10));controls.addView(art);
        }else controls.addView(new Space(this),new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout mid=box(false);mid.setGravity(17);controls.addView(mid);
        if(music)mid.addView(action(R.drawable.ic_previous,"Previous song",v->player.seekToPrevious()),dp(50),dp(50));else mid.addView(button("−"+step()+" s",false,v->jump(-step()*1000)));
        play=button("Play",true,v->{
            if(player==null)return;
            if(video.isPlaying())video.pause();else video.start();
            refresh();
        });
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(66),dp(66));p.setMargins(dp(12),0,dp(12),0);mid.addView(play,p);
        if(music)mid.addView(action(R.drawable.ic_next,"Next song",v->player.seekToNext()),dp(50),dp(50));else mid.addView(button("+"+step()+" s",false,v->jump(step()*1000)));
        if(!music)controls.addView(new Space(this),new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=box(false); controls.addView(bottom);
        resize=button("Fit",false,v->new AlertDialog.Builder(this).setTitle("Video size")
            .setItems(sizes,(d,i)->resetSize(i)).show());
        if(!music)bottom.addView(resize);
        else bottom.addView(button("Queue",false,v->{
            String[] names=new String[queue.size()];for(int i=0;i<names.length;i++)names[i]=songName(queue.get(i));
            new AlertDialog.Builder(this).setTitle("Queue").setItems(names,(d,i)->{player.seekTo(i,0);player.play();}).show();
        }));
        resetSize(prefs.getInt("size",1));
        flex(bottom,new Space(this));
        if(!music)bottom.addView(button("Rotate",false,v->setRequestedOrientation(viewport.getWidth()>viewport.getHeight()?7:6)));
        flex(bottom,new Space(this));
        bottom.addView(button(speeds[num(music?"musicSpeed":"speed",2)]+"×",false,v->{
            if(player==null)return;

            new AlertDialog.Builder(this).setTitle("Playback speed").setItems(speeds,(d,i)->{
                if(player==null)return;
                boolean paused=!video.isPlaying();
                try{
                    player.setPlaybackSpeed(Float.parseFloat(speeds[i]));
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
                if(current==uri && !music){controls.setVisibility(controls.isShown()?8:0);refresh();}return true;
            }
            public void onLongPress(MotionEvent e){
                if(current==uri && player!=null && enabled("longPress") && video.isPlaying()){
                    beforeHold=player.getPlaybackParameters().speed;holding=true;player.setPlaybackSpeed(2f);hint("2×");
                }
            }
            public boolean onDoubleTap(MotionEvent e){
                if(current==uri && enabled("double"))jump(e.getX()<root.getWidth()/2?-step()*1000:step()*1000);return true;
            }
        });
        feedback=label("",16,Color.WHITE);
        feedback.setPadding(dp(16),dp(10),dp(16),dp(10));
        feedback.setBackground(shape(0xdb18241f,24));feedback.setVisibility(View.GONE);
        root.addView(feedback,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        gestures(surface,taps);
        begin();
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
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);save();b.putParcelable("video",current);b.putBoolean("music",music);}
    protected void onPause(){
        if(video!=null){
            save();
            if(!background() && !isInPictureInPictureMode()){
                pausedByApp=video.isPlaying();video.pause();
            }
        }
        super.onPause();
    }
    protected void onResume(){super.onResume();if(pausedByApp && video!=null){pausedByApp=false;video.start();}}
    protected void onStop(){save();if(video!=null && !background() && !isInPictureInPictureMode() && video.isPlaying()){pausedByApp=true;video.pause();}super.onStop();}
    protected void onRestart(){super.onRestart();if(video==null && folders)home();}
    public void onBackPressed(){if(video!=null)home();else if(screen>=-1)settingsBack();else if(selected!=null){selected=null;home();}else if(!folders || audioTab){folders=true;audioTab=false;home();}else super.onBackPressed();}
    protected void onDestroy(){if(video!=null)video.stopPlayback();handler.removeCallbacksAndMessages(null);scanner.shutdownNow();previews.shutdownNow();super.onDestroy();}
}
