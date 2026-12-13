package dev.luma.player;

import android.content.Context;
import androidx.media3.common.audio.*;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;

final class StereoOutput extends DefaultRenderersFactory {
    private final int balance;
    StereoOutput(Context context,int balance){
        super(context);
        this.balance=balance;
    }
    @Override protected AudioSink buildAudioSink(Context context,boolean floating,boolean playbackParams){
        if(balance==0)return super.buildAudioSink(context,floating,playbackParams);
        ChannelMixingAudioProcessor mixer=new ChannelMixingAudioProcessor();
        mixer.putChannelMixingMatrix(new ChannelMixingMatrix(2,2,
            new float[]{balance==1?1:0,0,0,balance==2?1:0}));
        return new DefaultAudioSink.Builder(context).setAudioProcessors(new AudioProcessor[]{mixer})
            .setEnableAudioTrackPlaybackParams(playbackParams).build();
    }
}
