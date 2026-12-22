package app.namou;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class NavIcon extends View {
    private final String icon;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    NavIcon(Context c, String icon, int color) {
        super(c); this.icon = icon; p.setColor(color);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    private void line(Canvas c, float... xy) {
        Path path = new Path(); path.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(xy[i], xy[i+1]);
        c.drawPath(path, p);
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float scale = Math.min(getWidth(), getHeight()) / 24f;
        c.translate((getWidth()-24*scale)/2, (getHeight()-24*scale)/2); c.scale(scale, scale);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f);
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        switch (icon) {
            case "home":
                line(c,3,11,12,3,21,11); line(c,5,10,5,21,10,21,10,15,14,15,14,21,19,21,19,10); break;
            case "study":
                line(c,12,6,8,4,3,5,3,19,8,18,12,20,16,18,21,19,21,5,16,4,12,6,12,20); break;
            case "prayer":
                Path moon = new Path(); moon.moveTo(16,3); moon.cubicTo(8,3,4,9,6,15);
                moon.cubicTo(8,22,17,23,21,16); moon.cubicTo(12,18,8,10,16,3); c.drawPath(moon,p);
                c.drawLine(19,5,19,10,p); c.drawLine(16.5f,7.5f,21.5f,7.5f,p); break;
            case "assistant":
                line(c,12,2,14.8f,9.2f,22,12,14.8f,14.8f,12,22,9.2f,14.8f,2,12,9.2f,9.2f,12,2); break;
            case "focus":
                c.drawCircle(12,13,8,p); line(c,12,8,12,13,16,15); line(c,9,2,15,2); break;
            case "dhikr":
                c.drawCircle(12,12,8,p); c.drawCircle(12,12,3,p); break;
            case "growth":
                line(c,3,20,21,20); line(c,5,16,10,11,14,14,20,5); break;
            case "challenges":
                c.drawCircle(12,12,9,p); c.drawCircle(12,12,4,p); break;
            default:
                for (int x=5; x<=19; x+=7) c.drawCircle(x,12,1.5f,p);
        }
    }
}
