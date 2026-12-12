package com.ekolayzir.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

import java.util.Locale;

/**
 * Frekans tepkisi grafiği. Toplam eğriyi (bantlar + bas/tiz + AutoEq) çizer; 10 tutamaç
 * parmakla yukarı/aşağı sürüklenerek bantlar ayarlanır.
 */
public class EqCurveView extends View {
    public interface Listener {
        void onBandChanged(int band, float gainDb, boolean finished);
    }

    private static final float VIEW_RANGE_DB = 15f;
    private static final float F_MIN = 20f, F_MAX = 20000f;

    private EqModel model;
    private Listener listener;
    private int dragging = -1;

    private final float dp;
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zero = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curve = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handleRing = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valueText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path fillPath = new Path();
    private int accent;

    public EqCurveView(Context c) {
        super(c);
        dp = getResources().getDisplayMetrics().density;
        accent = c.getColor(R.color.accent);
        grid.setColor(0x22FFFFFF);
        grid.setStrokeWidth(1 * dp);
        zero.setColor(0x55FFFFFF);
        zero.setStrokeWidth(1.2f * dp);
        text.setColor(0x99FFFFFF);
        text.setTextSize(10 * dp);
        curve.setColor(accent);
        curve.setStyle(Paint.Style.STROKE);
        curve.setStrokeWidth(2.5f * dp);
        curve.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        handle.setColor(Color.WHITE);
        handleRing.setColor(accent);
        handleRing.setStyle(Paint.Style.STROKE);
        handleRing.setStrokeWidth(3 * dp);
        valueText.setColor(Color.WHITE);
        valueText.setTextSize(10 * dp);
        valueText.setTextAlign(Paint.Align.CENTER);
        setContentDescription(c.getString(R.string.graph_description));
    }

    public void setModel(EqModel m) {
        model = m;
        invalidate();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    private float left() { return 30 * dp; }
    private float right() { return getWidth() - 12 * dp; }
    private float top() { return 22 * dp; }
    private float bottom() { return getHeight() - 20 * dp; }

    private float xOf(float f) {
        double t = Math.log(f / F_MIN) / Math.log(F_MAX / F_MIN);
        return (float) (left() + t * (right() - left()));
    }

    private float fOf(float x) {
        double t = (x - left()) / (right() - left());
        return (float) (F_MIN * Math.pow(F_MAX / F_MIN, t));
    }

    private float yOf(float db) {
        float t = (VIEW_RANGE_DB - EqMath.clamp(db, -VIEW_RANGE_DB, VIEW_RANGE_DB)) / (2 * VIEW_RANGE_DB);
        return top() + t * (bottom() - top());
    }

    private float dbOf(float y) {
        float t = (y - top()) / (bottom() - top());
        return VIEW_RANGE_DB - t * 2 * VIEW_RANGE_DB;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        fill.setShader(new LinearGradient(0, top(), 0, bottom(),
                (accent & 0x00FFFFFF) | 0x55000000, (accent & 0x00FFFFFF) | 0x05000000, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        if (model == null) return;
        // dB çizgileri
        text.setTextAlign(Paint.Align.RIGHT);
        for (int db = -12; db <= 12; db += 6) {
            float y = yOf(db);
            c.drawLine(left(), y, right(), y, db == 0 ? zero : grid);
            c.drawText((db > 0 ? "+" : "") + db, left() - 4 * dp, y + 3.5f * dp, text);
        }
        // frekans çizgileri
        text.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < EqMath.CENTERS.length; i++) {
            float x = xOf(EqMath.CENTERS[i]);
            c.drawLine(x, top(), x, bottom(), grid);
            c.drawText(EqMath.CENTER_LABELS[i], x, getHeight() - 5 * dp, text);
        }
        // toplam eğri
        path.reset();
        fillPath.reset();
        int steps = Math.max(60, (int) ((right() - left()) / (2 * dp)));
        for (int i = 0; i <= steps; i++) {
            float x = left() + (right() - left()) * i / steps;
            float y = yOf(model.totalAt(fOf(x)));
            if (i == 0) {
                path.moveTo(x, y);
                fillPath.moveTo(x, yOf(0));
            }
            path.lineTo(x, y);
            fillPath.lineTo(x, y);
        }
        fillPath.lineTo(right(), yOf(0));
        fillPath.close();
        c.drawPath(fillPath, fill);
        c.drawPath(path, curve);
        // tutamaçlar (bant değerleri)
        for (int i = 0; i < EqMath.CENTERS.length; i++) {
            float x = xOf(EqMath.CENTERS[i]);
            float y = yOf(model.bands[i]);
            float r = (i == dragging ? 9 : 6.5f) * dp;
            c.drawCircle(x, y, r, handle);
            c.drawCircle(x, y, r, handleRing);
            if (i == dragging || model.bands[i] != 0) {
                c.drawText(String.format(Locale.ROOT, "%+.1f", model.bands[i]), x, y - r - 4 * dp, valueText);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (model == null) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                float best = Float.MAX_VALUE;
                for (int i = 0; i < EqMath.CENTERS.length; i++) {
                    float d = Math.abs(xOf(EqMath.CENTERS[i]) - e.getX());
                    if (d < best) { best = d; dragging = i; }
                }
                getParent().requestDisallowInterceptTouchEvent(true);
                update(e.getY(), false);
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                if (dragging >= 0) update(e.getY(), false);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging >= 0) update(e.getY(), true);
                dragging = -1;
                getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void update(float y, boolean finished) {
        float db = Math.round(dbOf(y) * 2f) / 2f; // 0,5 dB adım
        db = EqMath.clamp(db, EqMath.BAND_MIN_DB, EqMath.BAND_MAX_DB);
        model.bands[dragging] = db;
        invalidate();
        if (listener != null) listener.onBandChanged(dragging, db, finished);
    }
}
