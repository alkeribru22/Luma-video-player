package dev.luma.player;

import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import androidx.media3.exoplayer.ExoPlayer;

public class PlaybackService extends Service {
    static ExoPlayer active;
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent intent,int flags,int id){
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("play","Playback",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Main.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent pause=PendingIntent.getService(this,1,new Intent(this,PlaybackService.class)
            .setAction("pause"),PendingIntent.FLAG_IMMUTABLE);
        startForeground(11,new Notification.Builder(this,"play").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Luma").setContentText("Background playback").setContentIntent(open)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,"Pause",pause).build()).build());
        if(active==null || (intent!=null && "pause".equals(intent.getAction()))){
            if(active!=null)active.pause();
            stopSelf();
        }
        return START_NOT_STICKY;
    }
    public void onTaskRemoved(Intent root){
        if(active!=null)active.pause();
        stopSelf();
    }
}
