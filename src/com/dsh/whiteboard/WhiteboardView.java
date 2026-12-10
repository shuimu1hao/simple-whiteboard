package com.dsh.whiteboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * 白板画布 v2：
 * - 画笔/橡皮/直线/箭头/矩形/椭圆，全部实时预览（含绘制中的笔画）
 * - 画布缩放平移：任意工具下双指捏合缩放/平移；"画布"工具单指平移；"移动"工具拖空白也可平移
 * - 取色器：吸取画布上任意像素（含插入的流程图图片）
 * - 纸底色可自定义，橡皮跟随底色
 * - 导出按全部内容包围盒渲染，不受当前缩放影响
 */
public class WhiteboardView extends View {

    public static final String T_PEN = "pen", T_ERASER = "eraser",
            T_LINE = "line", T_ARROW = "arrow", T_RECT = "rect",
            T_OVAL = "oval", T_TEXT = "text", T_MOVE = "move", T_PICK = "pick", T_CANVAS = "canvas";

    public interface Callback {
        void onColorPicked(int color);
        void onViewChanged(float scale);
        /** 请求文字输入/编辑对话框；isNew=true 时确定后需把 item 加入 items */
        void onTextRequest(Item item, boolean isNew);
    }

    /** 一个白板元素：stroke / shape / image（坐标均为世界坐标） */
    public static class Item {
        public String type;
        public ArrayList<float[]> pts = new ArrayList<float[]>();
        public boolean eraser;
        public String kind;
        public float x1, y1, x2, y2;
        public int color = 0xFF222222;
        public float width = 6f;
        public String path, mermaid;
        public float x, y, scale = 1f;
        // text
        public String text;
        public float size = 40f;
    }

    public final ArrayList<Item> items = new ArrayList<Item>();
    public String tool = T_PEN;
    public int color = 0xFF222222;
    public float strokeWidth = 6f;
    public int bgColor = 0xFFFFFFFF;
    public float lastTextSize = 40f;
    public Callback callback;

    /** 画布类型：infinite 无限画布 / a4 有限画布（210:297） */
    public String canvasType = "infinite";
    public float pageW = 1080f, pageH = 1527f; // A4 世界尺寸
    private static final int WORKSPACE = 0xFFDDD6CB;

    // 画布变换
    private float viewScale = 1f, offX = 0f, offY = 0f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final HashMap<String, Bitmap> bmpCache = new HashMap<String, Bitmap>();

    // 手势状态
    private Item curStroke;
    private Item previewShape;
    private Item dragImg;
    private boolean panMode, canvasGesture;
    private float lastX, lastY, downX, downY;
    private float pinchDist0, pinchScale0;          // 图片捏合
    private float gMidX0, gMidY0, gDist0, gScale0, gOffX0, gOffY0; // 画布捏合

    public WhiteboardView(Context c) {
        super(c);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    private float wx(float x) { return (x - offX) / viewScale; }
    private float wy(float y) { return (y - offY) / viewScale; }

    public float getViewScale() { return viewScale; }

    private void notifyView() {
        if (callback != null) callback.onViewChanged(viewScale);
    }

    // ---------- 绘制 ----------

    @Override
    protected void onDraw(Canvas c) {
        drawScene(c, true);
    }

    /** 完整场景：背景 + 画布变换 + （A4 页面）+ 元素 + 实时预览 */
    private void drawScene(Canvas c, boolean live) {
        boolean a4 = "a4".equals(canvasType);
        c.drawColor(a4 ? WORKSPACE : bgColor);
        c.save();
        c.translate(offX, offY);
        c.scale(viewScale, viewScale);
        if (a4) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(bgColor);
            c.drawRect(0, 0, pageW, pageH, paint);
            c.clipRect(0, 0, pageW, pageH);
        }
        for (Item it : items) drawItem(c, it);
        if (live && curStroke != null) drawItem(c, curStroke);      // 实时笔迹
        if (live && previewShape != null) drawItem(c, previewShape); // 实时形状预览
        c.restore();
        if (a4) {
            c.save();
            c.translate(offX, offY);
            c.scale(viewScale, viewScale);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0xFFB8AF9F);
            paint.setStrokeWidth(2f / viewScale);
            c.drawRect(0, 0, pageW, pageH, paint);
            c.restore();
        }
    }

    private void drawItem(Canvas c, Item it) {
        if ("stroke".equals(it.type)) {
            drawStroke(c, it);
        } else if ("shape".equals(it.type)) {
            drawShape(c, it);
        } else if ("image".equals(it.type)) {
            Bitmap b = getBitmap(it.path);
            if (b != null) {
                Matrix m = new Matrix();
                m.postTranslate(it.x, it.y);
                m.postScale(it.scale, it.scale, it.x, it.y);
                c.drawBitmap(b, m, null);
            }
        } else if ("text".equals(it.type)) {
            if (it.text == null || it.text.isEmpty()) return;
            StaticLayout sl = textLayout(it);
            c.save();
            c.translate(it.x, it.y);
            sl.draw(c);
            c.restore();
        }
    }

    private StaticLayout textLayout(Item it) {
        textPaint.setColor(it.color);
        textPaint.setTextSize(it.size);
        return new StaticLayout(it.text, textPaint, 100000,
                Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
    }

    /** 文字实际包围盒宽高 */
    private float[] textSize(Item it) {
        StaticLayout sl = textLayout(it);
        float w = 0;
        for (int i = 0; i < sl.getLineCount(); i++) w = Math.max(w, sl.getLineWidth(i));
        return new float[]{Math.max(w, 1), Math.max(sl.getHeight(), 1)};
    }

    private void drawStroke(Canvas c, Item it) {
        if (it.pts.size() < 1) return;
        paint.setColor(it.eraser ? bgColor : it.color);
        paint.setStrokeWidth(it.width);
        paint.setStyle(Paint.Style.STROKE);
        path.reset();
        float[] p0 = it.pts.get(0);
        path.moveTo(p0[0], p0[1]);
        if (it.pts.size() == 1) {
            path.lineTo(p0[0] + 0.1f, p0[1]);
        } else {
            for (int i = 1; i < it.pts.size(); i++) {
                float[] prev = it.pts.get(i - 1), cur = it.pts.get(i);
                path.quadTo(prev[0], prev[1], (prev[0] + cur[0]) / 2, (prev[1] + cur[1]) / 2);
            }
            float[] last = it.pts.get(it.pts.size() - 1);
            path.lineTo(last[0], last[1]);
        }
        c.drawPath(path, paint);
    }

    private void drawShape(Canvas c, Item it) {
        paint.setColor(it.color);
        paint.setStrokeWidth(it.width);
        paint.setStyle(Paint.Style.STROKE);
        float x1 = it.x1, y1 = it.y1, x2 = it.x2, y2 = it.y2;
        if ("rect".equals(it.kind)) {
            c.drawRect(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2), paint);
        } else if ("oval".equals(it.kind)) {
            c.drawOval(new RectF(Math.min(x1, x2), Math.min(y1, y2), Math.max(x1, x2), Math.max(y1, y2)), paint);
        } else {
            c.drawLine(x1, y1, x2, y2, paint);
            if ("arrow".equals(it.kind)) drawArrowHead(c, x1, y1, x2, y2, it.width);
        }
    }

    private void drawArrowHead(Canvas c, float x1, float y1, float x2, float y2, float w) {
        double ang = Math.atan2(y2 - y1, x2 - x1);
        float len = 14f + w * 2.2f;
        double a1 = ang + Math.PI * 0.82, a2 = ang - Math.PI * 0.82;
        c.drawLine(x2, y2, x2 + (float) (len * Math.cos(a1)), y2 + (float) (len * Math.sin(a1)), paint);
        c.drawLine(x2, y2, x2 + (float) (len * Math.cos(a2)), y2 + (float) (len * Math.sin(a2)), paint);
    }

    private Bitmap getBitmap(String p) {
        if (p == null) return null;
        Bitmap b = bmpCache.get(p);
        if (b == null || b.isRecycled()) {
            if (!new File(p).exists()) return null;
            b = BitmapFactory.decodeFile(p);
            if (b != null) bmpCache.put(p, b);
        }
        return b;
    }

    // ---------- 触摸 ----------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        float fx = wx(x), fy = wy(y);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x; downY = y;
                lastX = x; lastY = y;
                panMode = false;
                canvasGesture = false;
                if (T_PEN.equals(tool) || T_ERASER.equals(tool)) {
                    curStroke = new Item();
                    curStroke.type = "stroke";
                    curStroke.eraser = T_ERASER.equals(tool);
                    curStroke.color = T_ERASER.equals(tool) ? 0xFFFFFFFF : color;
                    curStroke.width = T_ERASER.equals(tool) ? Math.max(strokeWidth * 3, 24f) : strokeWidth;
                    curStroke.pts.add(new float[]{fx, fy});
                } else if (T_MOVE.equals(tool)) {
                    dragImg = hitMovable(fx, fy);
                    panMode = dragImg == null;
                } else if (T_CANVAS.equals(tool)) {
                    panMode = true;
                } else if (T_PICK.equals(tool) || T_TEXT.equals(tool)) {
                    // 抬手时取色 / 弹文字输入
                } else {
                    previewShape = new Item();
                    previewShape.type = "shape";
                    previewShape.kind = tool;
                    previewShape.color = color;
                    previewShape.width = strokeWidth;
                    previewShape.x1 = previewShape.x2 = fx;
                    previewShape.y1 = previewShape.y2 = fy;
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2) {
                    // 第二指落下：放弃进行中的笔画/形状，进入捏合
                    curStroke = null;
                    previewShape = null;
                    if (dragImg != null) {
                        pinchDist0 = spacing(e);
                        pinchScale0 = "text".equals(dragImg.type) ? dragImg.size : dragImg.scale;
                    } else {
                        panMode = false;
                        canvasGesture = true;
                        gMidX0 = (e.getX(0) + e.getX(1)) / 2;
                        gMidY0 = (e.getY(0) + e.getY(1)) / 2;
                        gDist0 = Math.max(1f, spacing(e));
                        gScale0 = viewScale;
                        gOffX0 = offX;
                        gOffY0 = offY;
                    }
                }
                invalidate();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (canvasGesture && e.getPointerCount() >= 2) {
                    float mx = (e.getX(0) + e.getX(1)) / 2;
                    float my = (e.getY(0) + e.getY(1)) / 2;
                    float ns = clamp(gScale0 * spacing(e) / gDist0, 0.2f, 8f);
                    offX = mx - (gMidX0 - gOffX0) * ns / gScale0;
                    offY = my - (gMidY0 - gOffY0) * ns / gScale0;
                    viewScale = ns;
                    notifyView();
                } else if (dragImg != null && e.getPointerCount() >= 2 && pinchDist0 > 0) {
                    float ratio = spacing(e) / pinchDist0;
                    if ("text".equals(dragImg.type))
                        dragImg.size = clamp(pinchScale0 * ratio, 8f, 400f);
                    else
                        dragImg.scale = clamp(pinchScale0 * ratio, 0.15f, 6f);
                } else if (dragImg != null) {
                    dragImg.x += (x - lastX) / viewScale;
                    dragImg.y += (y - lastY) / viewScale;
                } else if (panMode) {
                    offX += x - lastX;
                    offY += y - lastY;
                } else if (curStroke != null) {
                    float[] lp = curStroke.pts.get(curStroke.pts.size() - 1);
                    if (Math.abs(fx - lp[0]) + Math.abs(fy - lp[1]) > 1.5f / viewScale)
                        curStroke.pts.add(new float[]{fx, fy});
                } else if (previewShape != null) {
                    previewShape.x2 = fx;
                    previewShape.y2 = fy;
                }
                lastX = x; lastY = y;
                invalidate();
                return true;

            case MotionEvent.ACTION_POINTER_UP: {
                int remain = e.getActionIndex() == 0 ? 1 : 0;
                if (remain < e.getPointerCount()) {
                    lastX = e.getX(remain);
                    lastY = e.getY(remain);
                }
                canvasGesture = false;
                pinchDist0 = 0;
                panMode = false;
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (curStroke != null) {
                    items.add(curStroke);
                    curStroke = null;
                }
                if (previewShape != null) {
                    float dx = (previewShape.x2 - previewShape.x1) * viewScale;
                    float dy = (previewShape.y2 - previewShape.y1) * viewScale;
                    if (dx * dx + dy * dy > 36) items.add(previewShape);
                    previewShape = null;
                }
                if (T_PICK.equals(tool) && e.getActionMasked() == MotionEvent.ACTION_UP
                        && Math.abs(x - downX) + Math.abs(y - downY) < 12) {
                    int c = pickColorAt(x, y);
                    color = c;
                    tool = T_PEN;
                    if (callback != null) callback.onColorPicked(c);
                }
                boolean tapUp = e.getActionMasked() == MotionEvent.ACTION_UP
                        && Math.abs(x - downX) + Math.abs(y - downY) < 12;
                if (T_TEXT.equals(tool) && tapUp && callback != null) {
                    Item it = new Item();
                    it.type = "text";
                    it.color = color;
                    it.size = lastTextSize;
                    it.x = wx(x);
                    it.y = wy(y);
                    it.text = "";
                    callback.onTextRequest(it, true);
                }
                if (T_MOVE.equals(tool) && tapUp && dragImg != null
                        && "text".equals(dragImg.type) && callback != null) {
                    callback.onTextRequest(dragImg, false);
                }
                dragImg = null;
                panMode = false;
                canvasGesture = false;
                pinchDist0 = 0;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private float spacing(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1), dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private Item hitMovable(float fx, float fy) {
        for (int i = items.size() - 1; i >= 0; i--) {
            Item it = items.get(i);
            if ("image".equals(it.type)) {
                Bitmap b = getBitmap(it.path);
                if (b == null) continue;
                float w = b.getWidth() * it.scale, h = b.getHeight() * it.scale;
                if (fx >= it.x && fx <= it.x + w && fy >= it.y && fy <= it.y + h) return it;
            } else if ("text".equals(it.type)) {
                if (it.text == null || it.text.isEmpty()) continue;
                float[] wh = textSize(it);
                if (fx >= it.x && fx <= it.x + wh[0] && fy >= it.y && fy <= it.y + wh[1]) return it;
            }
        }
        return null;
    }

    // ---------- 操作 ----------

    public void undo() {
        if (!items.isEmpty()) {
            items.remove(items.size() - 1);
            invalidate();
        }
    }

    public void clearAll() {
        items.clear();
        invalidate();
    }

    /** 以视图中心为锚点缩放画布 */
    public void zoomBy(float f) {
        float ns = clamp(viewScale * f, 0.2f, 8f);
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        offX = cx - (cx - offX) * ns / viewScale;
        offY = cy - (cy - offY) * ns / viewScale;
        viewScale = ns;
        invalidate();
        notifyView();
    }

    public void resetView() {
        viewScale = 1f;
        offX = offY = 0f;
        invalidate();
        notifyView();
    }

    /** 切换画布前清空全部状态 */
    public void reset() {
        items.clear();
        curStroke = null;
        previewShape = null;
        dragImg = null;
        panMode = false;
        canvasGesture = false;
        viewScale = 1f;
        offX = offY = 0f;
        bgColor = 0xFFFFFFFF;
        canvasType = "infinite";
        pageW = 1080f;
        pageH = 1527f;
        invalidate();
        notifyView();
    }

    /** A4 页面适配到视口（居中，留边） */
    public void fitPage() {
        if (getWidth() == 0 || getHeight() == 0) return;
        float s = Math.min(getWidth() / pageW, getHeight() / pageH) * 0.94f;
        viewScale = s;
        offX = (getWidth() - pageW * s) / 2f;
        offY = (getHeight() - pageH * s) / 2f;
        invalidate();
        notifyView();
    }

    /** 取色器：渲染屏幕坐标 (sx,sy) 处的 1 像素 */
    public int pickColorAt(float sx, float sy) {
        Bitmap b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.translate(-sx, -sy);
        drawScene(c, false);
        int px = b.getPixel(0, 0);
        b.recycle();
        return px;
    }

    /** 把流程图图片放到可视区（A4 则放到页面）中央 */
    public void addImage(String pngPath, String mermaid) {
        Bitmap b = getBitmap(pngPath);
        if (b == null) return;
        Item it = new Item();
        it.type = "image";
        it.path = pngPath;
        it.mermaid = mermaid;
        if ("a4".equals(canvasType)) {
            float s = Math.min(1f, pageW * 0.7f / b.getWidth());
            it.scale = s;
            it.x = pageW / 2f - b.getWidth() * s / 2f;
            it.y = pageH / 2f - b.getHeight() * s / 2f;
        } else {
            float s = Math.min(1f, (getWidth() * 0.7f / viewScale) / b.getWidth());
            it.scale = s;
            it.x = wx(getWidth() / 2f) - b.getWidth() * s / 2f;
            it.y = wy(getHeight() / 2f) - b.getHeight() * s / 2f;
        }
        items.add(it);
        invalidate();
    }

    // ---------- 导出 ----------

    /** 全部内容包围盒（世界坐标），空返回 null */
    private RectF contentBounds() {
        if (items.isEmpty()) return null;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Item it : items) {
            if ("stroke".equals(it.type)) {
                float m = it.width;
                for (float[] p : it.pts) {
                    minX = Math.min(minX, p[0] - m); maxX = Math.max(maxX, p[0] + m);
                    minY = Math.min(minY, p[1] - m); maxY = Math.max(maxY, p[1] + m);
                }
            } else if ("shape".equals(it.type)) {
                float m = it.width + 16;
                minX = Math.min(minX, Math.min(it.x1, it.x2) - m);
                maxX = Math.max(maxX, Math.max(it.x1, it.x2) + m);
                minY = Math.min(minY, Math.min(it.y1, it.y2) - m);
                maxY = Math.max(maxY, Math.max(it.y1, it.y2) + m);
            } else if ("text".equals(it.type)) {
                if (it.text == null || it.text.isEmpty()) continue;
                float[] wh = textSize(it);
                minX = Math.min(minX, it.x); maxX = Math.max(maxX, it.x + wh[0]);
                minY = Math.min(minY, it.y); maxY = Math.max(maxY, it.y + wh[1]);
            } else {
                Bitmap b = getBitmap(it.path);
                if (b == null) continue;
                minX = Math.min(minX, it.x); maxX = Math.max(maxX, it.x + b.getWidth() * it.scale);
                minY = Math.min(minY, it.y); maxY = Math.max(maxY, it.y + b.getHeight() * it.scale);
            }
        }
        if (minX > maxX) return null;
        return new RectF(minX, minY, maxX, maxY);
    }

    /** 渲染导出：A4 按整页渲染；无限画布按全部内容包围盒渲染，均不受当前缩放影响 */
    public Bitmap renderBitmap(float exportScale) {
        if ("a4".equals(canvasType)) {
            int pw = (int) clamp(pageW * exportScale, 1, 6000);
            int ph = (int) clamp(pageH * exportScale, 1, 6000);
            Bitmap b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(bgColor);
            c.scale(exportScale, exportScale);
            c.clipRect(0, 0, pageW, pageH);
            for (Item it : items) drawItem(c, it);
            return b;
        }
        RectF bb = contentBounds();
        float minX, minY, w, h;
        if (bb == null) {
            minX = wx(0); minY = wy(0);
            w = getWidth() / viewScale;
            h = getHeight() / viewScale;
        } else {
            float margin = 30;
            minX = bb.left - margin; minY = bb.top - margin;
            w = bb.width() + margin * 2;
            h = bb.height() + margin * 2;
        }
        int pw = (int) clamp(w * exportScale, 1, 6000);
        int ph = (int) clamp(h * exportScale, 1, 6000);
        Bitmap b = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(bgColor);
        c.scale(exportScale, exportScale);
        c.translate(-minX, -minY);
        for (Item it : items) drawItem(c, it);
        return b;
    }

    // ---------- 持久化 ----------

    public void saveState(File f) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : items) {
                JSONObject o = new JSONObject();
                o.put("type", it.type);
                if ("stroke".equals(it.type)) {
                    JSONArray pts = new JSONArray();
                    for (float[] p : it.pts) { pts.put(p[0]); pts.put(p[1]); }
                    o.put("pts", pts);
                    o.put("color", it.color);
                    o.put("width", it.width);
                    o.put("eraser", it.eraser);
                } else if ("shape".equals(it.type)) {
                    o.put("kind", it.kind);
                    o.put("x1", it.x1); o.put("y1", it.y1);
                    o.put("x2", it.x2); o.put("y2", it.y2);
                    o.put("color", it.color);
                    o.put("width", it.width);
                } else if ("text".equals(it.type)) {
                    o.put("text", it.text == null ? "" : it.text);
                    o.put("size", it.size);
                    o.put("color", it.color);
                    o.put("x", it.x); o.put("y", it.y);
                } else {
                    o.put("path", it.path);
                    o.put("mermaid", it.mermaid == null ? "" : it.mermaid);
                    o.put("x", it.x); o.put("y", it.y);
                    o.put("scale", it.scale);
                }
                arr.put(o);
            }
            JSONObject root = new JSONObject();
            root.put("bg", bgColor);
            root.put("viewScale", viewScale);
            root.put("offX", offX);
            root.put("offY", offY);
            root.put("canvasType", canvasType);
            root.put("pageW", pageW);
            root.put("pageH", pageH);
            root.put("items", arr);
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(root.toString().getBytes(Charset.forName("UTF-8")));
            fos.close();
        } catch (Exception ignored) {
        }
    }

    public void loadState(File f) {
        if (!f.exists()) return;
        try {
            byte[] buf = new byte[(int) f.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int n = fis.read(buf);
            fis.close();
            String text = new String(buf, 0, Math.max(0, n), Charset.forName("UTF-8")).trim();
            JSONArray arr;
            if (text.startsWith("{")) {
                JSONObject root = new JSONObject(text);
                bgColor = root.optInt("bg", 0xFFFFFFFF);
                viewScale = (float) root.optDouble("viewScale", 1);
                offX = (float) root.optDouble("offX", 0);
                offY = (float) root.optDouble("offY", 0);
                canvasType = root.optString("canvasType", "infinite");
                pageW = (float) root.optDouble("pageW", 1080);
                pageH = (float) root.optDouble("pageH", 1527);
                arr = root.getJSONArray("items");
            } else {
                arr = new JSONArray(text); // 旧版存档
            }
            items.clear();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Item it = new Item();
                it.type = o.getString("type");
                if ("stroke".equals(it.type)) {
                    JSONArray pts = o.getJSONArray("pts");
                    for (int j = 0; j + 1 < pts.length(); j += 2)
                        it.pts.add(new float[]{(float) pts.getDouble(j), (float) pts.getDouble(j + 1)});
                    it.color = o.getInt("color");
                    it.width = (float) o.getDouble("width");
                    it.eraser = o.optBoolean("eraser", it.color == 0xFFFFFFFF);
                } else if ("shape".equals(it.type)) {
                    it.kind = o.getString("kind");
                    it.x1 = (float) o.getDouble("x1"); it.y1 = (float) o.getDouble("y1");
                    it.x2 = (float) o.getDouble("x2"); it.y2 = (float) o.getDouble("y2");
                    it.color = o.getInt("color");
                    it.width = (float) o.getDouble("width");
                } else if ("text".equals(it.type)) {
                    it.text = o.optString("text", "");
                    if (it.text.isEmpty()) continue;
                    it.size = (float) o.optDouble("size", 40);
                    it.color = o.getInt("color");
                    it.x = (float) o.getDouble("x");
                    it.y = (float) o.getDouble("y");
                } else {
                    it.path = o.getString("path");
                    it.mermaid = o.optString("mermaid", "");
                    if (it.mermaid.isEmpty()) it.mermaid = null;
                    if (!new File(it.path).exists()) continue;
                    it.x = (float) o.getDouble("x"); it.y = (float) o.getDouble("y");
                    it.scale = (float) o.optDouble("scale", 1);
                }
                items.add(it);
            }
            invalidate();
            notifyView();
        } catch (Exception ignored) {
        }
    }
}
