package com.shomer.launcher;

import android.content.Context;
import android.content.ContentProviderClient;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.InputStream;

/** Read only the selected Home slot; Settings owns files and all wallpaper writes. */
final class HomeWallpaper {
    static final String AUTHORITY = "com.shomer.settings.wallpaper.v2";
    static final String PERMISSION = "com.shomer.settings.permission.WALLPAPER_V2";
    static final Uri URI = Uri.parse("content://"+AUTHORITY);
    private static final long MAX_BYTES = 3_200_000;
    final String ref;
    final Bitmap image;
    final int color, darkest, brightest;
    private HomeWallpaper(String ref, Bitmap image, int color) {
        this.ref=ref; this.image=image; this.color=color;
        int loR=255,loG=255,loB=255, hiR=0,hiG=0,hiB=0;
        if(image!=null) { int[] row=new int[image.getWidth()]; for(int y=0;y<image.getHeight();y++){ image.getPixels(row,0,row.length,0,y,row.length,1); for(int pixel:row){int r=(pixel>>16)&255,g=(pixel>>8)&255,b=pixel&255; if((pixel>>>24)!=255){loR=loG=loB=0;hiR=hiG=hiB=255;} else {loR=Math.min(loR,r);loG=Math.min(loG,g);loB=Math.min(loB,b);hiR=Math.max(hiR,r);hiG=Math.max(hiG,g);hiB=Math.max(hiB,b);}} } }
        darkest=image==null?color:(loR<<16)|(loG<<8)|loB; brightest=image==null?color:(hiR<<16)|(hiG<<8)|hiB;
    }
    static HomeWallpaper original() { return new HomeWallpaper("default",null,0); }
    private static boolean trusted(Context c) {
        try {
            PackageManager pm=c.getPackageManager(); ProviderInfo p=pm.resolveContentProvider(AUTHORITY,0);
            return p!=null && p.enabled && p.exported && AppRules.SETTINGS.equals(p.packageName)
                    && PERMISSION.equals(p.readPermission) && PERMISSION.equals(p.writePermission)
                    && c.checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED
                    && pm.checkSignatures(c.getPackageName(), p.packageName)==PackageManager.SIGNATURE_MATCH;
        } catch(RuntimeException e){return false;}
    }
    static HomeWallpaper read(Context c, boolean light) {
        if(!trusted(c)) return original();
        String mode=light?"light":"dark";
        try(ContentProviderClient client=c.getContentResolver().acquireUnstableContentProviderClient(URI)) {
            if(client==null || !trusted(c)) return original();
            Bundle b=client.call("home",mode,null);
            if(b==null || !b.getBoolean("ok")) return original();
            String ref=b.getString("ref", "default");
            if(ref.startsWith("color:") && b.containsKey("color")) return new HomeWallpaper(ref,null,b.getInt("color")|0xFF000000);
            if(!ref.matches("photo:[0-9a-f]{64}")) return original();
            long rev=b.getLong("revision",-1); if(rev<0) return original();
            Uri file=URI.buildUpon().appendPath("home").appendPath(Long.toString(rev)).appendPath(mode).build();
            byte[] bytes;
            try(ParcelFileDescriptor fd=client.openFile(file,"r")) {
                if(fd==null || fd.getStatSize()<=0 || fd.getStatSize()>MAX_BYTES) return original();
                try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(fd.getFileDescriptor()))) {
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] scratch=new byte[8192];int n;
                    while((n=in.read(scratch))>=0) { if(n==0 || out.size()>MAX_BYTES-n) return original();out.write(scratch,0,n); }
                    bytes=out.toByteArray();
                }
            }
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
            if(bounds.outWidth<1 || bounds.outHeight<1 || bounds.outWidth>768 || bounds.outHeight>768) return original();
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=(Math.max(bounds.outWidth,bounds.outHeight)>640)?2:1;
            Bitmap photo=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
            return photo==null?original():new HomeWallpaper(ref,photo,0);
        } catch(Exception|OutOfMemoryError e) {return original();}
    }
    boolean custom(){return image!=null || ref.startsWith("color:");}
    /** Smallest safe theme scrim; already-light/dark pictures and colors retain their appearance. */
    Drawable drawable(boolean light) {
        final int alpha=WallpaperContrast.scrim(light,light?darkest:brightest);
        final int scrim=(alpha<<24)|(light?0xFFFFFF:0);
        return new Drawable() {
            private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas canvas) {
                Rect b=getBounds();
                if(image==null) { paint.setColor(color); canvas.drawRect(b,paint); paint.setColor(0xFFFFFFFF); } else {
                    float scale=Math.max(b.width()/(float)image.getWidth(), b.height()/(float)image.getHeight());
                    float w=image.getWidth()*scale,h=image.getHeight()*scale;
                    paint.setColor(light?0xFFFFFFFF:0xFF000000); canvas.drawRect(b,paint); paint.setColor(0xFFFFFFFF);
                    canvas.drawBitmap(image,null,new RectF(b.exactCenterX()-w/2,b.exactCenterY()-h/2,b.exactCenterX()+w/2,b.exactCenterY()+h/2),paint);
                }
                paint.setColor(scrim);canvas.drawRect(b,paint);paint.setColor(0xFFFFFFFF);
            }
            @Override public void setAlpha(int alpha) { }
            @Override public void setColorFilter(ColorFilter filter) { }
            @Override public int getOpacity() {return PixelFormat.OPAQUE;}
        };
    }
}
