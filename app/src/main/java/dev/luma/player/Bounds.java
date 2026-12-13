package dev.luma.player;

final class Bounds {
    int left,top,width,height;
    float x,y,scale;
    void update(int w,int h,int vw,int vh,int mode,float zoom,float panX,float panY){
        float fit=Math.min((float)w/vw,(float)h/vh);
        float fill=Math.max((float)w/vw,(float)h/vh);
        float factor=(mode==1?fill:mode==3?1f:fit)*zoom;
        width=Math.max(1,Math.round(mode==2?w*zoom:vw*factor));
        height=Math.max(1,Math.round(mode==2?h*zoom:vh*factor));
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
