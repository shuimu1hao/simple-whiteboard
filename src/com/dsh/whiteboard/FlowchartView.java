package com.dsh.whiteboard;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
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

/**
 * 独立流程图编辑器：节点(矩形/圆角/菱形/椭圆) + 箭头连线。
 * 模式：add 添加/点按改名, move 拖动节点/空白平移/轻点改名,
 *       connect 依次点两个节点连线/点连线改标签, delete 点谁删谁。
 * 支持导出 PNG 位图与 Mermaid 文本。
 */
public class FlowchartView extends View {

    public static final int RECT = 0, ROUND = 1, DIAMOND = 2, OVAL = 3;
    public static final String M_ADD = "add", M_MOVE = "move", M_CONNECT = "connect", M_DELETE = "delete";

    public static class Node {
        public int id, type;
        public String text;
        public float cx, cy, w = 190, h = 95;
    }

    public static class Edge {
        public int from, to;
        public String label = "";
    }

    public interface Listener {
        void onEditNode(Node n);
        void onEditEdge(Edge e);
    }

    public interface ScaleListener { void onScale(float scale); }

    public final ArrayList<Node> nodes = new ArrayList<Node>();
    public final ArrayList<Edge> edges = new ArrayList<Edge>();
    public String mode = M_ADD;
    public int nodeType = RECT;
    public Listener listener;
    public ScaleListener scaleListener;

    private int nextId = 1;
    private float offX = 0, offY = 0, scale = 1f;
    private Node dragNode;
    private int connectFrom = -1;
    private float lastX, lastY, downX, downY;
    private long downTime;
    private boolean moved;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    public FlowchartView(Context c) {
        super(c);
        textPaint.setColor(0xFF3D4449);
        textPaint.setTextSize(26f);
    }

    private float wx(float x) { return (x - offX) / scale; }
    private float wy(float y) { return (y - offY) / scale; }

    // ---------- 绘制 ----------

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(0xFFFAF7F2);
        c.save();
        c.translate(offX, offY);
        c.scale(scale, scale);
        for (Edge e : edges) drawEdge(c, e);
        for (Node n : nodes) drawNode(c, n);
        c.restore();
    }

    private void nodePath(Node n, Path p) {
        p.reset();
        float hw = n.w / 2, hh = n.h / 2;
        RectF r = new RectF(n.cx - hw, n.cy - hh, n.cx + hw, n.cy + hh);
        if (n.type == RECT) p.addRect(r, Path.Direction.CW);
        else if (n.type == ROUND) p.addRoundRect(r, 24f, 24f, Path.Direction.CW);
        else if (n.type == OVAL) p.addOval(r, Path.Direction.CW);
        else {
            p.moveTo(n.cx, n.cy - hh);
            p.lineTo(n.cx + hw, n.cy);
            p.lineTo(n.cx, n.cy + hh);
            p.lineTo(n.cx - hw, n.cy);
            p.close();
        }
    }

    private void drawNode(Canvas c, Node n) {
        nodePath(n, path);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        c.drawPath(path, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.5f);
        paint.setColor(n.id == connectFrom ? 0xFFD9A05B : 0xFF5B8A72);
        c.drawPath(path, paint);

        int tw = (int) Math.max(40, n.w - 28);
        StaticLayout sl = new StaticLayout(n.text == null ? "" : n.text, textPaint, tw,
                Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
        c.save();
        c.translate(n.cx - tw / 2f, n.cy - sl.getHeight() / 2f);
        sl.draw(c);
        c.restore();
    }

    /** 从节点中心朝 (tx,ty) 方向求形状边界交点 */
    private float[] boundary(Node n, float tx, float ty) {
        float dx = tx - n.cx, dy = ty - n.cy;
        float hw = n.w / 2, hh = n.h / 2;
        float adx = Math.abs(dx), ady = Math.abs(dy);
        if (adx < 0.001f && ady < 0.001f) return new float[]{n.cx, n.cy};
        float t;
        if (n.type == OVAL) {
            t = (float) (1.0 / Math.sqrt((dx * dx) / (hw * hw) + (dy * dy) / (hh * hh)));
        } else if (n.type == DIAMOND) {
            t = 1f / (adx / hw + ady / hh);
        } else {
            t = Math.min(adx < 0.001f ? Float.MAX_VALUE : hw / adx,
                         ady < 0.001f ? Float.MAX_VALUE : hh / ady);
        }
        return new float[]{n.cx + dx * t, n.cy + dy * t};
    }

    private Node find(int id) {
        for (Node n : nodes) if (n.id == id) return n;
        return null;
    }

    private void drawEdge(Canvas c, Edge e) {
        Node a = find(e.from), b = find(e.to);
        if (a == null || b == null) return;
        float[] p1 = boundary(a, b.cx, b.cy);
        float[] p2 = boundary(b, a.cx, a.cy);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(0xFF6E767D);
        c.drawLine(p1[0], p1[1], p2[0], p2[1], paint);
        // 箭头
        double ang = Math.atan2(p2[1] - p1[1], p2[0] - p1[0]);
        float len = 18f;
        double a1 = ang + Math.PI * 0.85, a2 = ang - Math.PI * 0.85;
        c.drawLine(p2[0], p2[1], p2[0] + (float) (len * Math.cos(a1)), p2[1] + (float) (len * Math.sin(a1)), paint);
        c.drawLine(p2[0], p2[1], p2[0] + (float) (len * Math.cos(a2)), p2[1] + (float) (len * Math.sin(a2)), paint);
        // 标签
        if (e.label != null && !e.label.isEmpty()) {
            float mx = (p1[0] + p2[0]) / 2, my = (p1[1] + p2[1]) / 2;
            StaticLayout sl = new StaticLayout(e.label, textPaint, 220,
                    Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xF0FFFFFF);
            c.drawRect(mx - sl.getWidth() / 2f - 4, my - sl.getHeight() / 2f - 2,
                    mx + sl.getWidth() / 2f + 4, my + sl.getHeight() / 2f + 2, paint);
            c.save();
            c.translate(mx - sl.getWidth() / 2f, my - sl.getHeight() / 2f);
            sl.draw(c);
            c.restore();
        }
    }

    // ---------- 命中 ----------

    private Node hitNode(float x, float y) {
        for (int i = nodes.size() - 1; i >= 0; i--) {
            Node n = nodes.get(i);
            float dx = Math.abs(x - n.cx), dy = Math.abs(y - n.cy);
            if (n.type == DIAMOND) {
                if (dx / (n.w / 2) + dy / (n.h / 2) <= 1f) return n;
            } else if (n.type == OVAL) {
                float rx = n.w / 2, ry = n.h / 2;
                if ((dx * dx) / (rx * rx) + (dy * dy) / (ry * ry) <= 1f) return n;
            } else {
                if (dx <= n.w / 2 && dy <= n.h / 2) return n;
            }
        }
        return null;
    }

    private Edge hitEdge(float x, float y) {
        for (Edge e : edges) {
            Node a = find(e.from), b = find(e.to);
            if (a == null || b == null) continue;
            float[] p1 = boundary(a, b.cx, b.cy), p2 = boundary(b, a.cx, a.cy);
            if (distToSeg(x, y, p1[0], p1[1], p2[0], p2[1]) < 16f / scale) return e;
        }
        return null;
    }

    private float distToSeg(float px, float py, float x1, float y1, float x2, float y2) {
        float dx = x2 - x1, dy = y2 - y1;
        float l2 = dx * dx + dy * dy;
        float t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - x1) * dx + (py - y1) * dy) / l2));
        float qx = x1 + t * dx, qy = y1 + t * dy;
        return (float) Math.sqrt((px - qx) * (px - qx) + (py - qy) * (py - qy));
    }

    // ---------- 触摸 ----------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        float fx = wx(x), fy = wy(y);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = x; lastY = y; downX = x; downY = y;
                downTime = System.currentTimeMillis();
                moved = false;
                if (M_MOVE.equals(mode)) dragNode = hitNode(fx, fy);
                return true;

            case MotionEvent.ACTION_MOVE:
                if (Math.abs(x - downX) + Math.abs(y - downY) > 8) moved = true;
                if (M_MOVE.equals(mode)) {
                    if (dragNode != null) {
                        dragNode.cx += (x - lastX) / scale;
                        dragNode.cy += (y - lastY) / scale;
                    } else {
                        offX += x - lastX;
                        offY += y - lastY;
                    }
                    lastX = x; lastY = y;
                    invalidate();
                }
                return true;

            case MotionEvent.ACTION_UP:
                boolean tap = !moved && System.currentTimeMillis() - downTime < 400;
                if (M_ADD.equals(mode)) {
                    Node n = hitNode(fx, fy);
                    if (n != null) {
                        if (listener != null) listener.onEditNode(n);
                    } else {
                        Node nn = new Node();
                        nn.id = nextId++;
                        nn.type = nodeType;
                        nn.text = "节点" + nn.id;
                        nn.cx = fx; nn.cy = fy;
                        if (nodeType == DIAMOND) { nn.w = 210; nn.h = 120; }
                        nodes.add(nn);
                        invalidate();
                        if (listener != null) listener.onEditNode(nn);
                    }
                } else if (M_MOVE.equals(mode)) {
                    if (tap && dragNode != null && listener != null) listener.onEditNode(dragNode);
                    dragNode = null;
                } else if (M_CONNECT.equals(mode)) {
                    Node n = hitNode(fx, fy);
                    if (n != null) {
                        if (connectFrom == -1) {
                            connectFrom = n.id;
                        } else if (connectFrom == n.id) {
                            connectFrom = -1;
                        } else {
                            boolean dup = false;
                            for (Edge ed : edges)
                                if (ed.from == connectFrom && ed.to == n.id) dup = true;
                            if (!dup) {
                                Edge ed = new Edge();
                                ed.from = connectFrom;
                                ed.to = n.id;
                                edges.add(ed);
                            }
                            connectFrom = -1;
                        }
                    } else {
                        Edge ed = hitEdge(fx, fy);
                        if (ed != null && listener != null) listener.onEditEdge(ed);
                        connectFrom = -1;
                    }
                    invalidate();
                } else if (M_DELETE.equals(mode)) {
                    Node n = hitNode(fx, fy);
                    if (n != null) {
                        nodes.remove(n);
                        for (int i = edges.size() - 1; i >= 0; i--) {
                            Edge ed = edges.get(i);
                            if (ed.from == n.id || ed.to == n.id) edges.remove(i);
                        }
                    } else {
                        Edge ed = hitEdge(fx, fy);
                        if (ed != null) edges.remove(ed);
                    }
                    invalidate();
                }
                return true;
        }
        return super.onTouchEvent(e);
    }

    // ---------- 操作 ----------

    public void clearAll() {
        nodes.clear();
        edges.clear();
        connectFrom = -1;
        nextId = 1;
        offX = offY = 0;
        scale = 1f;
        invalidate();
        notifyScale();
    }

    public void zoom(float f) {
        float ns = Math.max(0.4f, Math.min(2.5f, scale * f));
        // 以视图中心为锚点
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        offX = cx - (cx - offX) * ns / scale;
        offY = cy - (cy - offY) * ns / scale;
        scale = ns;
        invalidate();
        notifyScale();
    }

    public void resetView() {
        scale = 1f;
        offX = offY = 0f;
        invalidate();
        notifyScale();
    }

    public float getScale() { return scale; }

    private void notifyScale() {
        if (scaleListener != null) scaleListener.onScale(scale);
    }

    // ---------- 渲染导出 ----------

    public Bitmap renderBitmap(float exportScale) {
        if (nodes.isEmpty()) {
            Bitmap b = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888);
            new Canvas(b).drawColor(0xFFFFFFFF);
            return b;
        }
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (Node n : nodes) {
            minX = Math.min(minX, n.cx - n.w / 2);
            maxX = Math.max(maxX, n.cx + n.w / 2);
            minY = Math.min(minY, n.cy - n.h / 2);
            maxY = Math.max(maxY, n.cy + n.h / 2);
        }
        float margin = 50;
        minX -= margin; minY -= margin; maxX += margin; maxY += margin;
        int w = (int) ((maxX - minX) * exportScale), h = (int) ((maxY - minY) * exportScale);
        w = Math.max(1, Math.min(w, 6000));
        h = Math.max(1, Math.min(h, 6000));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFFFFFFFF);
        c.scale(exportScale, exportScale);
        c.translate(-minX, -minY);
        for (Edge e : edges) drawEdge(c, e);
        for (Node n : nodes) drawNode(c, n);
        return b;
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\"", "'").replace("\n", "<br/>");
    }

    public String toMermaid() {
        StringBuilder sb = new StringBuilder("flowchart TD\n");
        for (Node n : nodes) {
            String t = esc(n.text);
            String id = "N" + n.id;
            if (n.type == RECT) sb.append("    ").append(id).append("[\"").append(t).append("\"]\n");
            else if (n.type == ROUND) sb.append("    ").append(id).append("(\"").append(t).append("\")\n");
            else if (n.type == DIAMOND) sb.append("    ").append(id).append("{\"").append(t).append("\"}\n");
            else sb.append("    ").append(id).append("((\"").append(t).append("\"))\n");
        }
        for (Edge e : edges) {
            sb.append("    N").append(e.from);
            if (e.label != null && !e.label.isEmpty())
                sb.append(" -->|").append(esc(e.label)).append("| ");
            else sb.append(" --> ");
            sb.append("N").append(e.to).append("\n");
        }
        return sb.toString();
    }

    // ---------- 持久化 ----------

    public void saveState(File f) {
        try {
            JSONObject root = new JSONObject();
            root.put("nextId", nextId);
            JSONArray ns = new JSONArray();
            for (Node n : nodes) {
                JSONObject o = new JSONObject();
                o.put("id", n.id); o.put("type", n.type); o.put("text", n.text);
                o.put("cx", n.cx); o.put("cy", n.cy); o.put("w", n.w); o.put("h", n.h);
                ns.put(o);
            }
            JSONArray es = new JSONArray();
            for (Edge e : edges) {
                JSONObject o = new JSONObject();
                o.put("from", e.from); o.put("to", e.to); o.put("label", e.label);
                es.put(o);
            }
            root.put("nodes", ns);
            root.put("edges", es);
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
            JSONObject root = new JSONObject(new String(buf, 0, Math.max(0, n), Charset.forName("UTF-8")));
            nodes.clear();
            edges.clear();
            nextId = root.optInt("nextId", 1);
            JSONArray ns = root.getJSONArray("nodes");
            for (int i = 0; i < ns.length(); i++) {
                JSONObject o = ns.getJSONObject(i);
                Node nd = new Node();
                nd.id = o.getInt("id"); nd.type = o.getInt("type");
                nd.text = o.optString("text", "");
                nd.cx = (float) o.getDouble("cx"); nd.cy = (float) o.getDouble("cy");
                nd.w = (float) o.optDouble("w", 190); nd.h = (float) o.optDouble("h", 95);
                nodes.add(nd);
            }
            JSONArray es = root.getJSONArray("edges");
            for (int i = 0; i < es.length(); i++) {
                JSONObject o = es.getJSONObject(i);
                Edge e = new Edge();
                e.from = o.getInt("from"); e.to = o.getInt("to");
                e.label = o.optString("label", "");
                edges.add(e);
            }
            invalidate();
        } catch (Exception ignored) {
        }
    }
}
