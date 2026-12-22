package app.namou;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class MascotView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean excited;
    MascotView(Context c) { super(c); setContentDescription("شخصية نمو"); }
    void cheer(boolean value) { excited = value; invalidate(); }
    private void oval(Canvas c, int color, float l, float t, float r, float b) {
        p.setColor(color); c.drawOval(l,t,r,b,p);
    }
    private void leaf(Canvas c, int color, float... v) {
        Path path = new Path(); path.moveTo(v[0],v[1]);
        path.cubicTo(v[2],v[3],v[4],v[5],v[6],v[7]);
        path.cubicTo(v[8],v[9],v[10],v[11],v[0],v[1]);
        p.setColor(color); c.drawPath(path,p);
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float size = Math.min(getWidth(), getHeight());
        c.translate((getWidth()-size)/2, (getHeight()-size)/2); c.scale(size/64f,size/64f);
        float bounce = (float)Math.sin(android.os.SystemClock.uptimeMillis()/340.0) * (excited ? 2f : .7f);
        c.translate(0,bounce);
        oval(c,0x44304130,10,54,54,61);
        leaf(c,0xff62ad61,31,25,14,23,10,14,10,6,25,6,32,13);
        leaf(c,0xff88ca70,32,23,34,9,43,4,54,4,52,17,43,23);
        oval(c,0xff69b65f,12,19,52,55);
        oval(c,0xff83cc70,15,20,49,50);
        oval(c,0xff24412a,23,30,28,37);
        oval(c,0xff24412a,37,30,42,37);
        oval(c,0xfff6ae87,17,38,24,42);
        oval(c,0xfff6ae87,41,38,48,42);
        p.setColor(0xff24412a); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND); c.drawArc(27,35,37,43,15,150,false,p);
        p.setStyle(Paint.Style.FILL);
        if (isShown()) postInvalidateDelayed(40);
    }
}
