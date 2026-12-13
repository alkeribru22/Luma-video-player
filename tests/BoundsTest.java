package dev.luma.player;

public class BoundsTest {
    public static void main(String[] args){
        Bounds b=new Bounds();
        int count=0;
        for(int w:new int[]{360,801,1920,2048})
        for(int h:new int[]{320,721,1080,922})
        for(int vw:new int[]{720,1920})
        for(int vh:new int[]{1080,1280})
        for(int mode=0;mode<4;mode++)
        for(float zoom:new float[]{.25f,.5f,1,1.25f,3,4})
        for(int x:new int[]{-50000,0,50000})
        for(int y:new int[]{-50000,0,50000}){
            b.update(w,h,vw,vh,mode,zoom,x,y);
            check(w,b.width,b.left,x);
            check(h,b.height,b.top,y);
            if(mode==3 && zoom==1 && (b.width!=vw || b.height!=vh))throw new AssertionError("Original");
            if(mode==1 && zoom==1 && (b.width<w || b.height<h))throw new AssertionError("Fill");
            if(mode==2 && zoom==1 && (b.width!=w || b.height!=h))throw new AssertionError("Stretch");
            if(mode==0 && zoom==1 && (b.width>w || b.height>h))throw new AssertionError("Fit");
            count++;
        }
        System.out.println(count+" layout cases passed");
    }
    static void check(int available,int size,int start,int pan){
        if(size<=available || pan==0){
            if(Math.abs(2*start+size-available)>1)throw new AssertionError("Off center");
        }else if(start!=(pan>0?0:available-size))throw new AssertionError("Edge");
    }
}
