package cn.paperfly.workbench;

import android.content.Context;
import android.annotation.SuppressLint;
import android.graphics.*;
import android.view.View;
import cn.paperfly.workbench.model.*;
import java.util.*;

/** A static, symbolic Aero Stage preview of real saved cards; never captures or starts an application. */
@SuppressLint("ViewConstructor")
final class HomeWorkspacePreview extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RadialGradient glow=new RadialGradient(210,96,165,new int[]{0x28ffffff,0x00ffffff},null,Shader.TileMode.CLAMP);
    private final RectF iconBounds=new RectF();
    private final Path railCard=new Path();
    private final WorkspaceDefinition definition;
    private final Map<String,HomeAppAssets.Entry> assets;
    HomeWorkspacePreview(Context c,WorkspaceDefinition definition,Map<String,HomeAppAssets.Entry> assets){
        super(c);this.definition=definition;this.assets=assets;paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);int save=canvas.save();float scale=Math.min(getWidth()/320f,getHeight()/210f);
        canvas.translate((getWidth()-320*scale)/2,(getHeight()-210*scale)/2);canvas.scale(scale,scale);
        // Subtle stage container frame with ambient blue glow
        round(canvas,6,8,314,202,18,0x420b121c);
        strokeRound(canvas,6,8,314,202,18,1f,0x28ffffff);
        paint.setShader(glow);canvas.drawRoundRect(6,8,314,202,18,18,paint);paint.setShader(null);
        boolean populated=definition!=null&&!definition.cards.isEmpty();
        int railCount=populated?Math.min(3,definition.cards.size()-1):2;
        for(int i=1;i<=railCount;i++){
            float top=24+(i-1)*48;
            drawPerspectiveRail(canvas,18,top,72,top+38);
            if(populated)drawCard(canvas,definition.cards.get(i),36,top+22,16,false);
            else round(canvas,26,top+16,44,top+32,4,0x66e6e9ef);
        }
        // Main rounded window card
        round(canvas,88,20,300,164,15,0x3005070a);
        round(canvas,84,16,296,160,15,0xfff4f5f7);
        strokeRound(canvas,84,16,296,160,15,1f,0x55ffffff);
        if(populated)drawCard(canvas,definition.cards.get(0),190,82,42,true);
        else{
            round(canvas,170,62,210,102,10,0xff22252b);
            paint.setColor(0xfff5f6f8);paint.setStrokeWidth(2.4f);
            canvas.drawLine(190,73,190,91,paint);canvas.drawLine(181,82,199,82,paint);
        }
        round(canvas,136,122,244,127,2.5f,0xffd0d4dc);
        round(canvas,158,133,222,137,2,0xffdfe2e8);
        // Floating frosted Dock bar at bottom
        round(canvas,96,172,224,193,10.5f,0xa816181d);
        strokeRound(canvas,96,172,224,193,10.5f,1f,0x34ffffff);
        round(canvas,104,177,134,188,5.5f,0xfff2f4f7);
        for(int i=0;i<4;i++)round(canvas,142+i*18,177,153+i*18,188,4,0x77e6e9ef);
        canvas.restoreToCount(save);
    }
    private void drawPerspectiveRail(Canvas canvas,float l,float t,float r,float b){
        railCard.rewind();
        railCard.moveTo(l,t);
        railCard.lineTo(r,t+3);
        railCard.lineTo(r,b-3);
        railCard.lineTo(l,b);
        railCard.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x44ffffff);
        canvas.drawPath(railCard,paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0x38ffffff);
        canvas.drawPath(railCard,paint);
        paint.setStyle(Paint.Style.FILL);
    }
    private void drawCard(Canvas canvas,WorkspaceCard card,float x,float y,int size,boolean primary){
        int count=primary?Math.min(3,card.apps.size()):1;float gap=size+10;
        for(int i=0;i<count;i++){
            AppTarget app=card.apps.get(i);if(!primary)for(AppTarget member:card.apps)if(member.id.equals(card.focusedWindowId)){app=member;break;}
            float left=x-(count-1)*gap/2+i*gap-size/2f,top=y-size/2f;HomeAppAssets.Entry entry=assets.get(app.component);
            if(entry!=null&&entry.icon!=null){iconBounds.set(left,top,left+size,top+size);canvas.drawBitmap(entry.icon,null,iconBounds,paint);}
            else round(canvas,left,top,left+size,top+size,size*.24f,0xff74b2ff);
        }
        if(card.apps.size()>count){paint.setTextSize(primary?11:9);paint.setColor(primary?0xff2864b8:0xfff5f8fc);canvas.drawText("+"+(card.apps.size()-count),x+size*.6f,y+size*.5f,paint);}
    }
    private void round(Canvas c,float l,float t,float r,float b,float radius,int color){paint.setStyle(Paint.Style.FILL);paint.setColor(color);c.drawRoundRect(l,t,r,b,radius,radius,paint);}
    private void strokeRound(Canvas c,float l,float t,float r,float b,float radius,float width,int color){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(width);paint.setColor(color);c.drawRoundRect(l,t,r,b,radius,radius,paint);paint.setStyle(Paint.Style.FILL);}
}
