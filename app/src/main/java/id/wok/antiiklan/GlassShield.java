package id.wok.antiiklan;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Static vector artwork. Shaders are built only when protection changes. */
final class GlassShield extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shield = new Path(), tick = new Path();
    private Shader halo, fill, edge;
    private boolean active;
    GlassShield(Context context) {
        super(context);
        shield.moveTo(80,34);
        shield.cubicTo(98,44,112,45,116,48);
        shield.cubicTo(119,88,112,108,80,124);
        shield.cubicTo(48,108,41,88,44,48);
        shield.cubicTo(48,45,62,44,80,34);
        shield.close();
        tick.moveTo(63,78); tick.lineTo(75,90); tick.lineTo(98,65);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        rebuild();
    }
    void showActive(boolean value) {
        if (active!=value) { active=value; rebuild(); invalidate(); }
    }
    private void rebuild() {
        int accent=active?0xff67ffcc:0xff9ecaff;
        halo=new RadialGradient(80,80,80,(accent&0xffffff)|0x60000000,0,Shader.TileMode.CLAMP);
        fill=new LinearGradient(42,38,111,123,new int[]{0xfff5ffff,accent,active?0xff10998b:0xff536bcc},null,Shader.TileMode.CLAMP);
        edge=new LinearGradient(35,24,116,143,new int[]{0xeeffffff,0x22ffffff,accent},null,Shader.TileMode.CLAMP);
    }
    @Override protected void onDraw(Canvas c) {
        float k=Math.min(getWidth(),getHeight())/160f;
        c.save(); c.translate(getWidth()/2f-80*k,0); c.scale(k,k);
        paint.setStyle(Paint.Style.FILL); paint.setShader(halo); c.drawCircle(80,80,80,paint);
        paint.setStyle(Paint.Style.STROKE); paint.setShader(edge);
        paint.setStrokeWidth(1); c.drawCircle(80,80,71,paint);
        paint.setStrokeWidth(3); c.drawArc(15,15,145,145,-70,251,false,paint);
        paint.setStyle(Paint.Style.FILL); paint.setShader(fill); c.drawPath(shield,paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2); paint.setShader(edge); c.drawPath(shield,paint);
        paint.setShader(null); paint.setColor(0xff112b49); paint.setStrokeWidth(7);
        if(active) c.drawPath(tick,paint);
        else { c.drawArc(62,60,98,96,-52,284,false,paint); c.drawLine(80,54,80,75,paint); }
        c.restore();
    }
}
