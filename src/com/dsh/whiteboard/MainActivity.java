package com.dsh.whiteboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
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
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;

/** 白板主界面 v1.4：柔和自然风 UI */
public class MainActivity extends Activity {

    private static final int REQ_FLOW = 100, REQ_PNG = 101, REQ_MD = 102, REQ_LIBRARY = 103;

    private WhiteboardView board;
    private Library lib;
    private File libFile;
    private String currentId;
    private Button boardChip;

    private final ArrayList<Button> toolBtns = new ArrayList<Button>();
    private final String[] tools = {WhiteboardView.T_PEN, WhiteboardView.T_ERASER, WhiteboardView.T_LINE,
            WhiteboardView.T_ARROW, WhiteboardView.T_RECT, WhiteboardView.T_OVAL, WhiteboardView.T_TEXT,
            WhiteboardView.T_MOVE, WhiteboardView.T_PICK, WhiteboardView.T_CANVAS};
    private final String[] toolNames = {"画笔", "橡皮", "直线", "箭头", "矩形", "椭圆", "文字", "移动", "取色", "画布"};
    private final int[] palette = {0xFF3D4449, 0xFFC96F63, 0xFF6E93B8, 0xFF7FA882,
            0xFFD9A05B, 0xFF9B86B5, 0xFF6FB5B0, 0xFFA98467};

    private final ArrayList<GradientDrawable> swatchDrawables = new ArrayList<GradientDrawable>();
    private Button customColorBtn;
    private TextView zoomLabel;
    private TextView widthVal;

    private byte[] pendingPng;
    private String pendingMd;
    private String mdBaseName;
    private byte[] chainPng;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        board = new WhiteboardView(this);
        initLibrary();
        board.callback = new WhiteboardView.Callback() {
            public void onColorPicked(int c) {
                applyCustomColor(c);
                refreshTools();
                toast("已取色，切回画笔");
            }
            public void onViewChanged(float scale) {
                if (zoomLabel != null)
                    zoomLabel.setText(Math.round(scale * 100) + "%");
            }
            public void onTextRequest(WhiteboardView.Item item, boolean isNew) {
                showTextDialog(item, isNew);
            }
        };

        // 行1：工具（分组）
        LinearLayout r1 = row();
        for (int i = 0; i < tools.length; i++) {
            if (i == 2 || i == 7) r1.addView(divider());
            final String t = tools[i];
            Button btn = Ui.pill(this, toolNames[i], true);
            btn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    board.tool = t;
                    refreshTools();
                    if (WhiteboardView.T_MOVE.equals(t))
                        toast("拖动图片/文字；轻点文字可编辑；双指捏合缩放");
                    else if (WhiteboardView.T_PICK.equals(t))
                        toast("点画布任意位置吸取颜色");
                    else if (WhiteboardView.T_TEXT.equals(t))
                        toast("点画布任意位置输入文字");
                    else if (WhiteboardView.T_CANVAS.equals(t))
                        toast("单指拖动画布；任何工具下双指都可缩放");
                }
            });
            toolBtns.add(btn);
            r1.addView(btn);
        }
        root.addView(scroll(r1));

        // 行2：颜色 + 纸色 + 笔粗
        LinearLayout r2 = row();
        for (int i = 0; i < palette.length; i++) {
            final int idx = i;
            final int c = palette[i];
            Button sw = new Button(this);
            GradientDrawable d = Ui.oval(c);
            swatchDrawables.add(d);
            sw.setBackground(d);
            sw.setStateListAnimator(null);
            sw.setMinWidth(0);
            sw.setMinimumWidth(0);
            sw.setPadding(0, 0, 0, 0);
            int size = Ui.dp(this, 30);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            lp.setMargins(Ui.dp(this, 5), Ui.dp(this, 8), Ui.dp(this, 5), Ui.dp(this, 8));
            sw.setLayoutParams(lp);
            sw.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    board.color = c;
                    markSwatch(idx);
                    resetCustomBtn();
                }
            });
            r2.addView(sw);
        }
        customColorBtn = Ui.pill(this, "调色", true);
        customColorBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showColorPicker("轮盘调色 · 画笔", board.color, new ColorPick() {
                    public void onPick(int c) {
                        board.color = c;
                        applyCustomColor(c);
                    }
                });
            }
        });
        r2.addView(customColorBtn);
        Button bgBtn = Ui.pill(this, "纸色", true);
        bgBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickBackground(); }
        });
        r2.addView(bgBtn);
        r2.addView(divider());

        widthVal = new TextView(this);
        widthVal.setText("笔粗 " + (int) board.strokeWidth);
        widthVal.setTextSize(12f);
        widthVal.setTextColor(Ui.MUTED);
        r2.addView(widthVal);
        SeekBar widthBar = new SeekBar(this);
        widthBar.setMax(39);
        widthBar.setProgress((int) board.strokeWidth - 1);
        widthBar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        widthBar.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 150), ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 12), 0);
        widthBar.setLayoutParams(slp);
        widthBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                board.strokeWidth = p + 1;
                widthVal.setText("笔粗 " + (p + 1));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        r2.addView(widthBar);
        root.addView(scroll(r2));

        // 行3：画布名牌 + 动作
        LinearLayout r3 = row();
        boardChip = Ui.pill(this, "画布 ▾");
        boardChip.setBackground(Ui.fill(Ui.ACCENT_SOFT, Ui.dp(this, 22)));
        boardChip.setTextColor(Ui.ACCENT_INK);
        Library.Board cur = lib.board(currentId);
        if (cur != null) boardChip.setText(cur.name + " ▾");
        boardChip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivityForResult(new Intent(MainActivity.this, LibraryActivity.class), REQ_LIBRARY);
            }
        });
        r3.addView(boardChip);
        r3.addView(divider());
        Button undo = Ui.ghost(this, "撤销");
        undo.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { board.undo(); }
        });
        Button clear = Ui.ghost(this, "清空");
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("清空白板？")
                        .setMessage("当前画布所有内容将被删除，不可恢复。")
                        .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { board.clearAll(); }
                        })
                        .setNegativeButton("取消", null).show();
            }
        });
        r3.addView(undo);
        r3.addView(clear);
        r3.addView(divider());
        Button flow = Ui.pill(this, "流程图", true);
        flow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivityForResult(new Intent(MainActivity.this, FlowchartActivity.class), REQ_FLOW);
            }
        });
        Button export = Ui.primary(this, "导出");
        export.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("导出当前画布")
                        .setItems(new String[]{"图片（PNG）", "Markdown（含配套图片）"},
                                new DialogInterface.OnClickListener() {
                                    public void onClick(DialogInterface d, int which) {
                                        if (which == 0) startPngExport(null);
                                        else startMdExport();
                                    }
                                })
                        .setNegativeButton("取消", null).show();
            }
        });
        r3.addView(flow);
        r3.addView(export);
        root.addView(scroll(r3));

        // 画布区 + 悬浮缩放键
        FrameLayout canvasArea = new FrameLayout(this);
        canvasArea.addView(board, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout zoomBox = new LinearLayout(this);
        zoomBox.setOrientation(LinearLayout.VERTICAL);
        zoomBox.setBackground(Ui.fill(0xF2FFFFFF, Ui.dp(this, 22)));
        zoomBox.setPadding(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        Button zin = zoomBtn("＋", 13f);
        zin.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { board.zoomBy(1.25f); }
        });
        Button zreset = zoomBtn("复位", 10f);
        zreset.setTextColor(Ui.MUTED);
        zreset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if ("a4".equals(board.canvasType)) board.fitPage();
                else board.resetView();
            }
        });
        Button zout = zoomBtn("－", 13f);
        zout.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { board.zoomBy(0.8f); }
        });
        zoomBox.addView(zin);
        zoomBox.addView(zreset);
        zoomBox.addView(zout);
        // 底部实时比例显示
        zoomLabel = new TextView(this);
        zoomLabel.setText(Math.round(board.getViewScale() * 100) + "%");
        zoomLabel.setTextSize(10f);
        zoomLabel.setTextColor(Ui.ACCENT_INK);
        zoomLabel.setGravity(Gravity.CENTER);
        zoomLabel.setSingleLine(true);
        zoomLabel.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 38), Ui.dp(this, 24)));
        zoomBox.addView(zoomLabel);
        FrameLayout.LayoutParams zlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        zlp.gravity = Gravity.BOTTOM | Gravity.END;
        zlp.setMargins(0, 0, Ui.dp(this, 14), Ui.dp(this, 18));
        canvasArea.addView(zoomBox, zlp);
        root.addView(canvasArea, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        refreshTools();
        markSwatch(0);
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

    private void refreshTools() {
        for (int i = 0; i < toolBtns.size(); i++)
            Ui.select(toolBtns.get(i), tools[i].equals(board.tool));
    }

    private void markSwatch(int idx) {
        for (int i = 0; i < swatchDrawables.size(); i++) {
            GradientDrawable d = swatchDrawables.get(i);
            if (i == idx) d.setStroke(Ui.dp(this, 2.5f), Ui.ACCENT);
            else d.setStroke(0, 0x00000000);
        }
    }

    private void resetCustomBtn() {
        customColorBtn.setText("调色");
        customColorBtn.setTextColor(Ui.INK);
        customColorBtn.setBackground(Ui.states(this, Ui.CHIP, Ui.CHIP_PRESS, 22));
    }

    private void applyCustomColor(int c) {
        markSwatch(-1);
        customColorBtn.setText("");
        customColorBtn.setBackground(Ui.fill(c, Ui.dp(this, 22)));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ---------- 文字输入 ----------

    private void showTextDialog(final WhiteboardView.Item it, final boolean isNew) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), 0);
        final EditText et = new EditText(this);
        et.setHint("输入文字（可多行）");
        et.setText(it.text == null ? "" : it.text);
        et.setMinLines(2);
        et.setGravity(Gravity.TOP);
        box.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView sizeLabel = new TextView(this);
        sizeLabel.setTextSize(12f);
        sizeLabel.setTextColor(Ui.MUTED);
        sizeLabel.setText("字号 " + Math.round(it.size));
        box.addView(sizeLabel);
        final SeekBar sizeBar = new SeekBar(this);
        sizeBar.setMax(148); // 12..160
        sizeBar.setProgress(Math.max(0, Math.min(148, Math.round(it.size) - 12)));
        sizeBar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        sizeBar.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        sizeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                sizeLabel.setText("字号 " + (p + 12));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(sizeBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(isNew ? "输入文字（颜色=当前画笔色）" : "编辑文字")
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String t = et.getText().toString();
                        it.size = sizeBar.getProgress() + 12;
                        board.lastTextSize = it.size;
                        if (t.trim().isEmpty()) {
                            if (!isNew) {
                                board.items.remove(it);
                                board.invalidate();
                                toast("已删除文字");
                            }
                            return;
                        }
                        it.text = t;
                        if (isNew) board.items.add(it);
                        board.invalidate();
                    }
                })
                .setNegativeButton("取消", null);
        if (!isNew) {
            builder.setNeutralButton("删除", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int w) {
                    board.items.remove(it);
                    board.invalidate();
                }
            });
        }
        builder.show();
    }

    // ---------- 画布库 ----------

    private void initLibrary() {
        libFile = new File(getFilesDir(), "library.json");
        boolean fresh = !libFile.exists();
        lib = Library.load(libFile);
        if (fresh) {
            Library.Folder f = new Library.Folder(Library.newId(), "默认");
            lib.folders.add(f);
            Library.Board b = new Library.Board(Library.newId(), "我的白板", f.id, "infinite");
            lib.boards.add(b);
            lib.lastBoard = b.id;
            File old = new File(getFilesDir(), "board.json");
            if (old.exists()) {
                try {
                    FileInputStream fis = new FileInputStream(old);
                    FileOutputStream fos = new FileOutputStream(lib.boardFile(getFilesDir(), b.id));
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = fis.read(buf)) > 0) fos.write(buf, 0, n);
                    fis.close();
                    fos.close();
                } catch (Exception ignored) {
                }
            }
            lib.save(libFile);
        }
        if (lib.boards.isEmpty()) {
            Library.Folder f = lib.folders.isEmpty()
                    ? new Library.Folder(Library.newId(), "默认") : lib.folders.get(0);
            if (lib.folders.isEmpty()) lib.folders.add(f);
            Library.Board b = new Library.Board(Library.newId(), "我的白板", f.id, "infinite");
            lib.boards.add(b);
            lib.lastBoard = b.id;
            lib.save(libFile);
        }
        String openId = lib.lastBoard;
        if (openId == null || lib.board(openId) == null) openId = lib.boards.get(0).id;
        loadBoard(openId);
    }

    private void loadBoard(String id) {
        Library.Board entry = lib.board(id);
        if (entry == null) return;
        currentId = id;
        lib.lastBoard = id;
        board.reset();
        board.canvasType = entry.type;
        File f = lib.boardFile(getFilesDir(), id);
        boolean existed = f.exists();
        board.loadState(f);
        if ("a4".equals(board.canvasType) && !existed) {
            board.post(new Runnable() {
                public void run() { board.fitPage(); }
            });
        }
        if (boardChip != null) boardChip.setText(entry.name + " ▾");
    }

    private String exportBase() {
        Library.Board b = currentId != null ? lib.board(currentId) : null;
        String name = b != null ? b.name : "whiteboard";
        return name + "_" + ExportUtil.ts();
    }

    // ---------- 轮盘调色 ----------

    private interface ColorPick { void onPick(int color); }

    private void showColorPicker(String title, int initial, final ColorPick cb) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 6));

        final View preview = new View(this);
        preview.setBackground(Ui.fill(initial, Ui.dp(this, 12)));
        box.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 34)));

        final TextView hex = new TextView(this);
        hex.setTextSize(12f);
        hex.setTextColor(Ui.MUTED);
        hex.setGravity(Gravity.CENTER);
        hex.setText(String.format("#%06X", 0xFFFFFF & initial));
        box.addView(hex, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final ColorWheelView wheel = new ColorWheelView(this);
        wheel.setColor(initial);
        int size = Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 72), Ui.dp(this, 300));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(size, size);
        wlp.gravity = Gravity.CENTER_HORIZONTAL;
        box.addView(wheel, wlp);

        TextView vt = new TextView(this);
        vt.setText("亮度");
        vt.setTextSize(12f);
        vt.setTextColor(Ui.MUTED);
        box.addView(vt);
        final SeekBar valBar = new SeekBar(this);
        valBar.setMax(100);
        valBar.setProgress((int) (wheel.getValue() * 100));
        valBar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        valBar.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        box.addView(valBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        wheel.listener = new ColorWheelView.OnColorChanged() {
            public void onChange(int c) {
                preview.setBackground(Ui.fill(c, Ui.dp(MainActivity.this, 12)));
                hex.setText(String.format("#%06X", 0xFFFFFF & c));
            }
        };
        valBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                wheel.setValue(p / 100f);
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        cb.onPick(wheel.getColor());
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    // ---------- 纸底色 ----------

    private static int contrastText(int bg) {
        int lum = (((bg >> 16) & 0xFF) * 299 + ((bg >> 8) & 0xFF) * 587 + (bg & 0xFF) * 114) / 1000;
        return lum < 128 ? 0xFFFFFFFF : Ui.INK;
    }

    private void pickBackground() {
        final int[] papers = {0xFFFFFFFF, 0xFFF7F3E3, 0xFFCCE8CF, 0xFFE3F2FD,
                0xFFE0E0E0, 0xFFFFF9C4, 0xFF2E4E3F, 0xFF263238};
        final String[] names = {"纯白", "米黄", "豆绿", "浅蓝", "浅灰", "淡黄", "墨绿黑板", "深灰黑板"};
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 4));
        final AlertDialog[] dlgHolder = new AlertDialog[1];
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 4; col++) {
                final int idx = row * 4 + col;
                Button b = new Button(this);
                b.setText(names[idx]);
                b.setTextSize(11f);
                b.setAllCaps(false);
                b.setSingleLine(true);
                b.setMinWidth(0);
                b.setMinimumWidth(0);
                b.setPadding(2, 2, 2, 2);
                b.setGravity(Gravity.CENTER);
                b.setBackground(Ui.fill(papers[idx], Ui.dp(this, 14)));
                b.setTextColor(contrastText(papers[idx]));
                b.setStateListAnimator(null);
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        board.bgColor = papers[idx];
                        board.invalidate();
                        if (dlgHolder[0] != null) dlgHolder[0].dismiss();
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1f);
                lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
                b.setLayoutParams(lp);
                line.addView(b);
            }
            box.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        Button custom = Ui.pill(this, "自定义纸色（色轮任选）");
        custom.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (dlgHolder[0] != null) dlgHolder[0].dismiss();
                showColorPicker("轮盘调色 · 纸底色", board.bgColor, new ColorPick() {
                    public void onPick(int c) {
                        board.bgColor = c;
                        board.invalidate();
                    }
                });
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(Ui.dp(this, 3), Ui.dp(this, 8), Ui.dp(this, 3), 0);
        box.addView(custom, clp);
        dlgHolder[0] = new AlertDialog.Builder(this)
                .setTitle("纸底色（橡皮跟随底色）")
                .setView(box)
                .setNegativeButton("取消", null).create();
        dlgHolder[0].show();
    }

    // ---------- 导出 ----------

    private void startPngExport(String baseName) {
        Bitmap b = board.renderBitmap(2f);
        byte[] data = ExportUtil.png(b);
        b.recycle();
        String base = baseName != null ? baseName : exportBase();
        if (baseName != null) chainPng = data;
        else pendingPng = data;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/png");
        i.putExtra(Intent.EXTRA_TITLE, base + ".png");
        startActivityForResult(i, REQ_PNG);
    }

    private void startMdExport() {
        String base = exportBase();
        mdBaseName = base;
        pendingMd = ExportUtil.boardMarkdown(base, board.items);
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, base + ".md");
        startActivityForResult(i, REQ_MD);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_LIBRARY) {
            lib = Library.load(libFile);
            String openId = data != null ? data.getStringExtra("boardId") : null;
            if (res == RESULT_OK && openId != null && lib.board(openId) != null) {
                loadBoard(openId);
            } else if (currentId == null || lib.board(currentId) == null) {
                if (lib.boards.isEmpty()) {
                    Library.Folder f = lib.folders.isEmpty()
                            ? new Library.Folder(Library.newId(), "默认") : lib.folders.get(0);
                    if (lib.folders.isEmpty()) lib.folders.add(f);
                    Library.Board b = new Library.Board(Library.newId(), "我的白板", f.id, "infinite");
                    lib.boards.add(b);
                    lib.save(libFile);
                }
                loadBoard(lib.boards.get(0).id);
            } else {
                boardChip.setText(lib.board(currentId).name + " ▾");
            }
            return;
        }
        if (req == REQ_FLOW) {
            if (res == RESULT_OK && data != null) {
                String tmp = data.getStringExtra("pngPath");
                String mermaid = data.getStringExtra("mermaid");
                if (tmp != null) {
                    try {
                        File dst = new File(getFilesDir(), "img_" + ExportUtil.ts() + ".png");
                        FileInputStream fis = new FileInputStream(tmp);
                        FileOutputStream fos = new FileOutputStream(dst);
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = fis.read(buf)) > 0) fos.write(buf, 0, n);
                        fis.close();
                        fos.close();
                        new File(tmp).delete();
                        board.addImage(dst.getAbsolutePath(), mermaid);
                        board.tool = WhiteboardView.T_MOVE;
                        refreshTools();
                        toast("已插入流程图，可拖动/双指缩放");
                    } catch (Exception e) {
                        toast("插入失败: " + e.getMessage());
                    }
                }
            }
            return;
        }
        if (res != RESULT_OK || data == null || data.getData() == null) {
            pendingPng = null;
            pendingMd = null;
            chainPng = null;
            return;
        }
        Uri uri = data.getData();
        if (req == REQ_MD && pendingMd != null) {
            boolean ok = ExportUtil.write(getContentResolver(), uri, pendingMd.getBytes(Charset.forName("UTF-8")));
            pendingMd = null;
            if (ok) {
                toast("MD 已导出，接着保存配套 PNG（同名）");
                startPngExport(mdBaseName);
            } else toast("导出失败");
        } else if (req == REQ_PNG) {
            byte[] png = chainPng != null ? chainPng : pendingPng;
            chainPng = null;
            pendingPng = null;
            if (png != null) {
                boolean ok = ExportUtil.write(getContentResolver(), uri, png);
                toast(ok ? "已导出 ✓" : "导出失败");
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (currentId != null) {
            board.saveState(lib.boardFile(getFilesDir(), currentId));
            lib.lastBoard = currentId;
        }
        lib.save(libFile);
    }
}
