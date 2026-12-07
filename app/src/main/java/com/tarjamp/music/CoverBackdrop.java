package com.tarjamp.music;
import android.graphics.*;
import android.graphics.drawable.Drawable;
final class CoverBackdrop extends Drawable{
    final Bitmap bitmap; final int base,tint; final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    CoverBackdrop(Bitmap b,int base,int tint){bitmap=b;this.base=base;this.tint=tint;}
    public void draw(Canvas c){Rect r=getBounds();paint.setAlpha(255);paint.setShader(null);c.drawColor(base);paint.setAlpha(155);c.drawBitmap(bitmap,null,r,paint);paint.setAlpha(255);int a=(base&0xffffff)|0x77000000,b=(base&0xffffff)|0xBB000000;paint.setShader(new LinearGradient(0,r.top,0,r.bottom,new int[]{a,b,base},new float[]{0,.53f,1},Shader.TileMode.CLAMP));c.drawRect(r,paint);paint.setShader(null);}
    public void setAlpha(int a){} public void setColorFilter(ColorFilter f){} public int getOpacity(){return PixelFormat.OPAQUE;}
}