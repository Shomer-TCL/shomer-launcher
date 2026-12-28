package com.shomer.launcher;

/** Theme-safe scrim against a conservative channel-wise darkest/brightest image sample. */
final class WallpaperContrast {
    private WallpaperContrast() {}
    static int scrim(boolean light,int worst) {
        int top=light?0xFFFFFF:0, text=light?0x4C5B70:0x9AA4B2;
        for(int alpha=0;alpha<=255;alpha++) if(ratio(blend(worst,top,alpha),text)>=4.5 &&
            (light?lum(blend(worst,top,alpha))>lum(text):lum(blend(worst,top,alpha))<lum(text))) return alpha;
        return 255;
    }
    static int blend(int base,int top,int alpha){int out=0;for(int shift:new int[]{16,8,0})out|=((((base>>shift)&255)*(255-alpha)+((top>>shift)&255)*alpha)/255)<<shift;return out;}
    private static double channel(int v){double x=v/255.0;return x<=0.04045?x/12.92:Math.pow((x+0.055)/1.055,2.4);}
    private static double lum(int x){return .2126*channel((x>>16)&255)+.7152*channel((x>>8)&255)+.0722*channel(x&255);}
    static double ratio(int a,int b){double x=lum(a),y=lum(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
}
