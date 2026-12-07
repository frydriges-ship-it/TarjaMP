package com.tarjamp.music;
import android.graphics.*;
import android.graphics.drawable.Drawable;
final class PlayerIcon extends Drawable {
 final String id; final int col,size; final Paint p=new Paint(3);
 PlayerIcon(String id,int col,int size){this.id=id;this.col=col;this.size=size;setBounds(0,0,size,size);}
 public int getIntrinsicWidth(){return size;} public int getIntrinsicHeight(){return size;}
 void line(Canvas c,float... xy){Path a=new Path();a.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)a.lineTo(xy[i],xy[i+1]);c.drawPath(a,p);}
 void tri(Canvas c,float a,float b,float x,float y,float z,float w){Path q=new Path();q.moveTo(a,b);q.lineTo(x,y);q.lineTo(z,w);q.close();p.setStyle(Paint.Style.FILL);c.drawPath(q,p);p.setStyle(Paint.Style.STROKE);}
 public void draw(Canvas c){c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);p.setColor(col);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
 switch(id){case "play":tri(c,7,3,21,12,7,21);break;case "pause":p.setStyle(Paint.Style.FILL);c.drawRoundRect(6,4,10,20,1,1,p);c.drawRoundRect(14,4,18,20,1,1,p);break;case "next":tri(c,4,4,17,12,4,20);line(c,20,4,20,20);break;case "prev":tri(c,20,4,7,12,20,20);line(c,4,4,4,20);break;
 case "shuffle":line(c,3,5,7,5,17,19,21,19);line(c,3,19,7,19,10,15);line(c,14,9,17,5,21,5);line(c,18,2,21,5,18,8);line(c,18,16,21,19,18,22);break;
 case "repeat":line(c,4,10,4,6,20,6);line(c,17,3,20,6,17,9);line(c,20,14,20,18,4,18);line(c,7,15,4,18,7,21);break;
 case "player":c.drawCircle(12,12,9,p);tri(c,10,7,16,12,10,17);break;case "library":c.drawRoundRect(3,4,7,20,1,1,p);c.drawRoundRect(10,4,14,20,1,1,p);line(c,17,5,21,19);break;case "editor":line(c,4,5,20,5);line(c,4,12,20,12);line(c,4,19,20,19);p.setStyle(Paint.Style.FILL);c.drawCircle(9,5,2.7f,p);c.drawCircle(15,12,2.7f,p);c.drawCircle(8,19,2.7f,p);break;
 case "folder":line(c,3,7,3,20,21,20,21,7,12,7,9,4,3,4,3,7);break;case "eq":line(c,3,9,3,15);line(c,9,4,9,20);line(c,15,7,15,17);line(c,21,3,21,21);break;case "queue":line(c,3,5,21,5);line(c,3,11,21,11);line(c,3,17,12,17);tri(c,15,15,21,19,15,23);break;case "more":p.setStyle(Paint.Style.FILL);c.drawCircle(12,5,1.8f,p);c.drawCircle(12,12,1.8f,p);c.drawCircle(12,19,1.8f,p);break;default:c.drawCircle(12,12,8,p);}c.restore();}
 public void setAlpha(int a){p.setAlpha(a);} public void setColorFilter(ColorFilter f){p.setColorFilter(f);} public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}