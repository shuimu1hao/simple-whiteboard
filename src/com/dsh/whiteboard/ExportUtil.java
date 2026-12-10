package com.dsh.whiteboard;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 导出小工具：PNG 编码、SAF 写入、时间戳、Markdown 组装 */
public class ExportUtil {

    public static String ts() {
        return new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
    }

    public static byte[] png(Bitmap b) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.PNG, 100, bos);
        return bos.toByteArray();
    }

    public static boolean write(ContentResolver cr, Uri uri, byte[] data) {
        try {
            OutputStream os = cr.openOutputStream(uri);
            if (os == null) return false;
            os.write(data);
            os.flush();
            os.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 白板 Markdown：引用同名 PNG + 每张插入的流程图附 Mermaid 源码 */
    public static String boardMarkdown(String baseName, java.util.ArrayList<WhiteboardView.Item> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("# 白板导出\n\n");
        sb.append("![白板](").append(baseName).append(".png)\n\n");
        int idx = 0;
        for (WhiteboardView.Item it : items) {
            if ("image".equals(it.type) && it.mermaid != null && !it.mermaid.isEmpty()) {
                idx++;
                sb.append("## 流程图 ").append(idx).append("\n\n");
                sb.append("```mermaid\n").append(it.mermaid);
                if (!it.mermaid.endsWith("\n")) sb.append("\n");
                sb.append("```\n\n");
            }
        }
        if (idx == 0) sb.append("_（本白板未插入流程图）_\n");
        return sb.toString();
    }

    public static String flowchartMarkdown(String mermaid) {
        return "# 流程图导出\n\n```mermaid\n" + mermaid
                + (mermaid.endsWith("\n") ? "" : "\n") + "```\n";
    }
}
