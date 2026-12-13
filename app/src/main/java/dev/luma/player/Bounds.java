package dev.luma.player;

final class Bounds {
    int left,top,width,height;
    float x,y,scale;
    void update(int w,int h,int vw,int vh,int mode,float zoom,float panX,float panY){
        float fit=Math.min((float)w/vw,(float)h/vh);
        float fill=Math.max((float)w/vw,(float)h/vh);
        float factor=mode==1?fill:fit*zoom;
        width=mode==2?w:Math.max(1,Math.round(vw*factor));
        height=mode==2?h:Math.max(1,Math.round(vh*factor));
        scale=mode==2?1:factor/fit;
        x=limit(panX,width-w);
        y=limit(panY,height-h);
        left=Math.round((w-width)/2f+x);
        top=Math.round((h-height)/2f+y);
    }
    private float limit(float value,int extra){
        float max=Math.max(0,extra/2f);
        return Math.min(max,Math.max(-max,value));
    }
}
