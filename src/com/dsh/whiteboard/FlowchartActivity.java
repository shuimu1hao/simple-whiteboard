package com.dsh.whiteboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;

/** 独立流程图模块 v1.4：柔和自然风 UI */
public class FlowchartActivity extends Activity implements FlowchartView.Listener {

    private static final int REQ_PNG = 201, REQ_MD = 202;

    private FlowchartView view;
    private final ArrayList<Button> modeBtns = new ArrayList<Button>();
    private final ArrayList<Button> typeBtns = new ArrayList<Button>();
    private final String[] modes = {FlowchartView.M_ADD, FlowchartView.M_MOVE, FlowchartView.M_CONNECT, FlowchartView.M_DELETE};
    private final String[] modeNames = {"添加", "移动", "连线", "删除"};
    private final String[] typeNames = {"矩形", "圆角", "菱形", "椭圆"};

    private byte[] pendingPng;
    private String pendingMd;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        view = new FlowchartView(this);
        view.listener = this;
        view.loadState(new File(getFilesDir(), "flowchart.json"));

        // 行1：模式
        LinearLayout r1 = row();
        for (int i = 0; i < modes.length; i++) {
            final String m = modes[i];
            Button btn = Ui.pill(this, modeNames[i], true);
            btn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    view.mode = m;
                    refresh();
                    if (FlowchartView.M_CONNECT.equals(m))
                        toast("依次点两个节点生成箭头；点连线可改标签");
                }
            });
            modeBtns.add(btn);
            r1.addView(btn);
        }
        r1.addView(divider());
        Button help = Ui.ghost(this, "帮助");
        help.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(FlowchartActivity.this)
                        .setTitle("流程图操作说明")
                        .setMessage("【添加】点空白处添加所选类型节点，点节点改文字\n"
                                + "【移动】拖动节点摆位置，拖空白平移画布，轻点节点改文字\n"
                                + "【连线】先点起点再点终点生成箭头；点连线可加标签\n"
                                + "【删除】点节点或连线删除\n"
                                + "【插入白板】把当前流程图作为图片放进白板，可拖动/双指缩放\n"
                                + "【导出】PNG 图片或 Mermaid 源码（MD）")
                        .setPositiveButton("知道了", null).show();
            }
        });
        r1.addView(help);
        root.addView(scroll(r1));

        // 行2：节点类型
        LinearLayout r2 = row();
        TextView label = new TextView(this);
        label.setText("节点");
        label.setTextSize(12f);
        label.setTextColor(Ui.MUTED);
        r2.addView(label);
        for (int i = 0; i < typeNames.length; i++) {
            final int t = i;
            Button btn = Ui.pill(this, typeNames[i], true);
            btn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    view.nodeType = t;
                    view.mode = FlowchartView.M_ADD;
                    refresh();
                }
            });
            typeBtns.add(btn);
            r2.addView(btn);
        }
        root.addView(scroll(r2));

        // 行3：动作
        LinearLayout r3 = row();
        Button insert = Ui.primary(this, "插入白板");
        insert.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { insertToBoard(); }
        });
        Button export = Ui.pill(this, "导出", true);
        export.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(FlowchartActivity.this)
                        .setTitle("导出流程图")
                        .setItems(new String[]{"图片（PNG）", "Markdown（Mermaid 源码）"},
                                new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int which) {
                                        if (which == 0) exportPng();
                                        else exportMd();
                                    }
                                })
                        .setNegativeButton("取消", null).show();
            }
        });
        Button clear = Ui.ghost(this, "清空");
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(FlowchartActivity.this)
                        .setTitle("清空流程图？")
                        .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { view.clearAll(); }
                        })
                        .setNegativeButton("取消", null).show();
            }
        });
        r3.addView(insert);
        r3.addView(export);
        r3.addView(clear);
        root.addView(scroll(r3));

        // 画布 + 悬浮缩放键
        FrameLayout area = new FrameLayout(this);
        area.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout zoomBox = new LinearLayout(this);
        zoomBox.setOrientation(LinearLayout.VERTICAL);
        zoomBox.setBackground(Ui.fill(0xF2FFFFFF, Ui.dp(this, 22)));
        zoomBox.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        Button zin = zoomBtn("＋", 13f);
        zin.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { view.zoom(1.25f); }
        });
        Button zreset = zoomBtn("复位", 10f);
        zreset.setTextColor(Ui.MUTED);
        zreset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { view.resetView(); }
        });
        Button zout = zoomBtn("－", 13f);
        zout.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { view.zoom(0.8f); }
        });
        zoomBox.addView(zin);
        zoomBox.addView(zreset);
        zoomBox.addView(zout);
        final TextView zoomLabel = new TextView(this);
        zoomLabel.setText(Math.round(view.getScale() * 100) + "%");
        zoomLabel.setTextSize(10f);
        zoomLabel.setTextColor(Ui.ACCENT_INK);
        zoomLabel.setGravity(Gravity.CENTER);
        zoomLabel.setSingleLine(true);
        zoomLabel.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 24)));
        zoomBox.addView(zoomLabel);
        view.scaleListener = new FlowchartView.ScaleListener() {
            public void onScale(float scale) {
                zoomLabel.setText(Math.round(scale * 100) + "%");
            }
        };
        FrameLayout.LayoutParams zlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        zlp.gravity = Gravity.BOTTOM | Gravity.END;
        zlp.setMargins(0, 0, Ui.dp(this, 14), Ui.dp(this, 18));
        area.addView(zoomBox, zlp);
        root.addView(area, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refresh();
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.dp(this, 10), Ui.dp(this, 3), Ui.dp(this, 10), Ui.dp(this, 3));
        return r;
    }

    private View divider() {
        View v = Ui.divider(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 1), Ui.dp(this, 22));
        lp.setMargins(Ui.dp(this, 7), 0, Ui.dp(this, 7), 0);
        v.setLayoutParams(lp);
        return v;
    }

    private Button zoomBtn(String text, float sizeSp) {
        Button z = new Button(this);
        z.setText(text);
        z.setTextSize(sizeSp);
        z.setTextColor(Ui.INK);
        z.setAllCaps(false);
        z.setSingleLine(true);
        z.setMinWidth(0);
        z.setMinimumWidth(0);
        z.setPadding(0, 0, 0, 0);
        z.setBackground(Ui.states(this, 0x00000000, Ui.CHIP, 19));
        z.setStateListAnimator(null);
        int size = Ui.dp(this, 38);
        z.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return z;
    }

    private HorizontalScrollView scroll(LinearLayout r) {
        HorizontalScrollView s = new HorizontalScrollView(this);
        s.setHorizontalScrollBarEnabled(false);
        s.addView(r, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    private void refresh() {
        for (int i = 0; i < modeBtns.size(); i++)
            Ui.select(modeBtns.get(i), modes[i].equals(view.mode));
        for (int i = 0; i < typeBtns.size(); i++)
            Ui.selectSand(typeBtns.get(i), i == view.nodeType);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ---------- 编辑对话框 ----------

    @Override
    public void onEditNode(final FlowchartView.Node n) {
        final EditText et = new EditText(this);
        et.setText(n.text);
        et.setHint("节点文字");
        new AlertDialog.Builder(this)
                .setTitle("节点文字")
                .setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        n.text = et.getText().toString();
                        view.invalidate();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    @Override
    public void onEditEdge(final FlowchartView.Edge e) {
        final EditText et = new EditText(this);
        et.setText(e.label);
        et.setHint("连线标签（可留空）");
        new AlertDialog.Builder(this)
                .setTitle("连线标签")
                .setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        e.label = et.getText().toString();
                        view.invalidate();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    // ---------- 插入白板 ----------

    private void insertToBoard() {
        if (view.nodes.isEmpty()) {
            toast("先画点内容再插入");
            return;
        }
        try {
            Bitmap b = view.renderBitmap(2f);
            File f = new File(getCacheDir(), "flow_insert_" + ExportUtil.ts() + ".png");
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(ExportUtil.png(b));
            fos.close();
            b.recycle();
            Intent data = new Intent();
            data.putExtra("pngPath", f.getAbsolutePath());
            data.putExtra("mermaid", view.toMermaid());
            setResult(RESULT_OK, data);
            finish();
        } catch (Exception e) {
            toast("插入失败: " + e.getMessage());
        }
    }

    // ---------- 导出 ----------

    private void exportPng() {
        Bitmap b = view.renderBitmap(2f);
        pendingPng = ExportUtil.png(b);
        b.recycle();
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/png");
        i.putExtra(Intent.EXTRA_TITLE, "flowchart_" + ExportUtil.ts() + ".png");
        startActivityForResult(i, REQ_PNG);
    }

    private void exportMd() {
        pendingMd = ExportUtil.flowchartMarkdown(view.toMermaid());
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, "flowchart_" + ExportUtil.ts() + ".md");
        startActivityForResult(i, REQ_MD);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        boolean ok = false;
        if (req == REQ_PNG && pendingPng != null) {
            ok = ExportUtil.write(getContentResolver(), uri, pendingPng);
            pendingPng = null;
        } else if (req == REQ_MD && pendingMd != null) {
            ok = ExportUtil.write(getContentResolver(), uri, pendingMd.getBytes(Charset.forName("UTF-8")));
            pendingMd = null;
        }
        toast(ok ? "已导出 ✓" : "导出失败");
    }

    @Override
    protected void onPause() {
        super.onPause();
        view.saveState(new File(getFilesDir(), "flowchart.json"));
    }
}
