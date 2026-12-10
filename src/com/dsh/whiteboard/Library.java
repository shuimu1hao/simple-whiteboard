package com.dsh.whiteboard;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.UUID;

/** 画布库：文件夹分组 + 画布元信息（名称/类型/归属），JSON 持久化 */
public class Library {

    public static class Folder {
        public String id, name;
        public Folder(String id, String name) { this.id = id; this.name = name; }
    }

    public static class Board {
        public String id, name, folderId, type; // type: infinite | a4
        public Board(String id, String name, String folderId, String type) {
            this.id = id; this.name = name; this.folderId = folderId; this.type = type;
        }
    }

    public final ArrayList<Folder> folders = new ArrayList<Folder>();
    public final ArrayList<Board> boards = new ArrayList<Board>();
    public String lastBoard = null;

    public static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public Folder folder(String id) {
        for (Folder f : folders) if (f.id.equals(id)) return f;
        return null;
    }

    public Board board(String id) {
        for (Board b : boards) if (b.id.equals(id)) return b;
        return null;
    }

    public File boardFile(File filesDir, String id) {
        File dir = new File(filesDir, "boards");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, id + ".json");
    }

    public void save(File f) {
        try {
            JSONObject root = new JSONObject();
            JSONArray fs = new JSONArray();
            for (Folder fo : folders) {
                JSONObject o = new JSONObject();
                o.put("id", fo.id); o.put("name", fo.name);
                fs.put(o);
            }
            JSONArray bs = new JSONArray();
            for (Board b : boards) {
                JSONObject o = new JSONObject();
                o.put("id", b.id); o.put("name", b.name);
                o.put("folderId", b.folderId); o.put("type", b.type);
                bs.put(o);
            }
            root.put("folders", fs);
            root.put("boards", bs);
            root.put("lastBoard", lastBoard == null ? "" : lastBoard);
            java.io.FileOutputStream fos = new java.io.FileOutputStream(f);
            fos.write(root.toString().getBytes(Charset.forName("UTF-8")));
            fos.close();
        } catch (Exception ignored) {
        }
    }

    public static Library load(File f) {
        Library lib = new Library();
        if (!f.exists()) return lib;
        try {
            byte[] buf = new byte[(int) f.length()];
            java.io.FileInputStream fis = new java.io.FileInputStream(f);
            int n = fis.read(buf);
            fis.close();
            JSONObject root = new JSONObject(new String(buf, 0, Math.max(0, n), Charset.forName("UTF-8")));
            JSONArray fs = root.getJSONArray("folders");
            for (int i = 0; i < fs.length(); i++) {
                JSONObject o = fs.getJSONObject(i);
                lib.folders.add(new Folder(o.getString("id"), o.getString("name")));
            }
            JSONArray bs = root.getJSONArray("boards");
            for (int i = 0; i < bs.length(); i++) {
                JSONObject o = bs.getJSONObject(i);
                lib.boards.add(new Board(o.getString("id"), o.getString("name"),
                        o.getString("folderId"), o.optString("type", "infinite")));
            }
            String lb = root.optString("lastBoard", "");
            lib.lastBoard = lb.isEmpty() ? null : lb;
        } catch (Exception ignored) {
        }
        return lib;
    }
}
