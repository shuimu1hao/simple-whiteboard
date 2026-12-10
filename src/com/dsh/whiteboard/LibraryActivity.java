package com.dsh.whiteboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;

/** 画布库管理 v1.4：卡片式柔和风 */
public class LibraryActivity extends Activity {

    private Library lib;
    private File libFile;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        libFile = new File(getFilesDir(), "library.json");
        lib = Library.load(libFile);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6));
        Button newFolder = Ui.pill(this, "新建文件夹", true);
        newFolder.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { newFolderDialog(); }
        });
        Button newBoard = Ui.primary(this, "新建画布");
        newBoard.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { newBoardDialog(); }
        });
        Button back = Ui.ghost(this, "返回");
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        bar.addView(newFolder);
        bar.addView(newBoard);
        bar.addView(back);
        HorizontalScrollView barScroll = new HorizontalScrollView(this);
        barScroll.setHorizontalScrollBarEnabled(false);
        barScroll.addView(bar, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(barScroll);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 24));
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        rebuild();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void persist() {
        lib.save(libFile);
        rebuild();
    }

    // ---------- 列表 ----------

    private void rebuild() {
        list.removeAllViews();
        if (lib.folders.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText("还没有文件夹，点上方「新建文件夹」开始");
            tv.setTextColor(Ui.MUTED);
            tv.setPadding(Ui.dp(this, 8), Ui.dp(this, 32), Ui.dp(this, 8), Ui.dp(this, 32));
            list.addView(tv);
            return;
        }
        for (final Library.Folder f : lib.folders) {
            // 文件夹卡片头
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setBackground(Ui.fill(Ui.CHIP, Ui.dp(this, 16)));
            head.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
            TextView name = new TextView(this);
            int count = 0;
            for (Library.Board b : lib.boards) if (b.folderId.equals(f.id)) count++;
            name.setText(f.name + " · " + count);
            name.setTextSize(14f);
            name.setTextColor(Ui.INK);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Button ren = Ui.ghost(this, "改名");
            ren.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { renameFolderDialog(f); }
            });
            Button del = Ui.ghost(this, "删除");
            del.setTextColor(Ui.DANGER);
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { deleteFolderDialog(f); }
            });
            head.addView(ren);
            head.addView(del);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.setMargins(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
            list.addView(head, hlp);

            boolean any = false;
            for (final Library.Board b : lib.boards) {
                if (!b.folderId.equals(f.id)) continue;
                any = true;
                list.addView(boardRow(b));
            }
            if (!any) {
                TextView tv = new TextView(this);
                tv.setText("空文件夹");
                tv.setTextSize(12f);
                tv.setTextColor(Ui.MUTED);
                tv.setPadding(Ui.dp(this, 16), Ui.dp(this, 6), 0, Ui.dp(this, 6));
                list.addView(tv);
            }
        }
    }

    private LinearLayout boardRow(final Library.Board b) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.fill(Ui.SURFACE, Ui.dp(this, 16)));
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));

        TextView name = new TextView(this);
        name.setText(b.name);
        name.setTextSize(14f);
        name.setTextColor(Ui.INK);
        name.setSingleLine(true);
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView tag = new TextView(this);
        boolean a4 = "a4".equals(b.type);
        tag.setText(a4 ? "A4" : "无限");
        tag.setTextSize(10f);
        tag.setTextColor(a4 ? Ui.SAND_INK : Ui.ACCENT_INK);
        tag.setBackground(Ui.fill(a4 ? Ui.SAND_SOFT : Ui.ACCENT_SOFT, Ui.dp(this, 8)));
        tag.setPadding(Ui.dp(this, 7), Ui.dp(this, 2), Ui.dp(this, 7), Ui.dp(this, 2));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.setMargins(0, 0, Ui.dp(this, 6), 0);
        row.addView(tag, tlp);

        Button open = Ui.primary(this, "打开");
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                lib.lastBoard = b.id;
                lib.save(libFile);
                Intent data = new Intent();
                data.putExtra("boardId", b.id);
                setResult(RESULT_OK, data);
                finish();
            }
        });
        Button ren = Ui.ghost(this, "改名");
        ren.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { renameBoardDialog(b); }
        });
        Button mov = Ui.ghost(this, "移动");
        mov.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { moveBoardDialog(b); }
        });
        Button del = Ui.ghost(this, "删除");
        del.setTextColor(Ui.DANGER);
        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { deleteBoardDialog(b); }
        });
        row.addView(open);
        row.addView(ren);
        row.addView(mov);
        row.addView(del);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(Ui.dp(this, 6), Ui.dp(this, 3), Ui.dp(this, 6), Ui.dp(this, 3));
        row.setLayoutParams(lp);
        return row;
    }

    // ---------- 文件夹操作 ----------

    private void newFolderDialog() {
        final EditText et = new EditText(this);
        et.setHint("文件夹名称");
        new AlertDialog.Builder(this)
                .setTitle("新建文件夹")
                .setView(et)
                .setPositiveButton("创建", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (n.isEmpty()) n = "未命名文件夹";
                        lib.folders.add(new Library.Folder(Library.newId(), n));
                        persist();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    private void renameFolderDialog(final Library.Folder f) {
        final EditText et = new EditText(this);
        et.setText(f.name);
        new AlertDialog.Builder(this)
                .setTitle("重命名文件夹")
                .setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (!n.isEmpty()) f.name = n;
                        persist();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    private void deleteFolderDialog(final Library.Folder f) {
        int count = 0;
        for (Library.Board b : lib.boards) if (b.folderId.equals(f.id)) count++;
        new AlertDialog.Builder(this)
                .setTitle("删除文件夹「" + f.name + "」？")
                .setMessage("其中 " + count + " 块画布将一并删除，不可恢复！")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        for (int i = lib.boards.size() - 1; i >= 0; i--) {
                            Library.Board b = lib.boards.get(i);
                            if (b.folderId.equals(f.id)) {
                                lib.boardFile(getFilesDir(), b.id).delete();
                                if (b.id.equals(lib.lastBoard)) lib.lastBoard = null;
                                lib.boards.remove(i);
                            }
                        }
                        lib.folders.remove(f);
                        persist();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    // ---------- 画布操作 ----------

    private void newBoardDialog() {
        if (lib.folders.isEmpty()) {
            lib.folders.add(new Library.Folder(Library.newId(), "默认"));
            persist();
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), 0);
        final EditText et = new EditText(this);
        et.setHint("画布名称");
        box.addView(et);
        TextView t1 = new TextView(this);
        t1.setText("所属文件夹");
        t1.setTextSize(12f);
        t1.setTextColor(Ui.MUTED);
        box.addView(t1);
        final Spinner folderSp = new Spinner(this);
        final ArrayList<Library.Folder> fs = new ArrayList<Library.Folder>(lib.folders);
        String[] fnames = new String[fs.size()];
        for (int i = 0; i < fs.size(); i++) fnames[i] = fs.get(i).name;
        folderSp.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, fnames));
        box.addView(folderSp);
        TextView t2 = new TextView(this);
        t2.setText("画布类型");
        t2.setTextSize(12f);
        t2.setTextColor(Ui.MUTED);
        box.addView(t2);
        final Spinner typeSp = new Spinner(this);
        typeSp.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"无限画布（大小不限，自由扩展）", "A4 画布（固定比例 210:297）"}));
        box.addView(typeSp);
        new AlertDialog.Builder(this)
                .setTitle("新建画布")
                .setView(box)
                .setPositiveButton("创建", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (n.isEmpty()) n = "未命名画布";
                        String type = typeSp.getSelectedItemPosition() == 1 ? "a4" : "infinite";
                        Library.Board b = new Library.Board(Library.newId(), n,
                                fs.get(folderSp.getSelectedItemPosition()).id, type);
                        lib.boards.add(b);
                        persist();
                        toast("已创建，点「打开」开始画");
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    private void renameBoardDialog(final Library.Board b) {
        final EditText et = new EditText(this);
        et.setText(b.name);
        new AlertDialog.Builder(this)
                .setTitle("重命名画布")
                .setView(et)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (!n.isEmpty()) b.name = n;
                        persist();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    private void moveBoardDialog(final Library.Board b) {
        final ArrayList<Library.Folder> fs = new ArrayList<Library.Folder>(lib.folders);
        String[] names = new String[fs.size()];
        int cur = 0;
        for (int i = 0; i < fs.size(); i++) {
            names[i] = fs.get(i).name;
            if (fs.get(i).id.equals(b.folderId)) cur = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("移动「" + b.name + "」到…")
                .setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        b.folderId = fs.get(which).id;
                        persist();
                        d.dismiss();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    private void deleteBoardDialog(final Library.Board b) {
        new AlertDialog.Builder(this)
                .setTitle("删除画布「" + b.name + "」？")
                .setMessage("画布内容将永久删除，不可恢复！")
                .setPositiveButton("删除", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        lib.boardFile(getFilesDir(), b.id).delete();
                        if (b.id.equals(lib.lastBoard)) lib.lastBoard = null;
                        lib.boards.remove(b);
                        persist();
                    }
                })
                .setNegativeButton("取消", null).show();
    }

    @Override
    public void finish() {
        lib.save(libFile);
        super.finish();
    }
}
