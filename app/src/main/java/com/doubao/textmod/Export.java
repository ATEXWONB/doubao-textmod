package com.doubao.textmod;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 导出豆包上下文为 Markdown。
 * 运行在豆包进程内（LSPosed），以 app 自身 uid 读 im_database_*。
 */
public class Export {

    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
    private static final SimpleDateFormat FILE_FMT = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA);

    public static String exportCurrent(Context ctx, String... anchors) throws Exception {
        return exportCurrentTo(ctx, dir(ctx), anchors);
    }

    public static String exportAll(Context ctx) throws Exception {
        return exportAllTo(ctx, dir(ctx));
    }

    public static String peekConversation(Context ctx, String... anchors) {
        DB d = null;
        try {
            d = open(ctx);
            String id = resolveConversation(d, anchors);
            if (id == null) return null;
            String n = conversationName(d, id);
            return n != null ? n : "会话 " + id;
        } catch (Throwable t) {
            return null;
        } finally {
            close(d);
        }
    }

    private static String resolveConversation(DB d, String... anchors) {
        if (anchors != null) {
            for (String a : anchors) {
                if (a == null || a.trim().length() == 0) continue;
                String id = findByText(d, a.trim());
                if (id != null) return id;
            }
        }
        return latestConversation(d);
    }

    public static String exportCurrentTo(Context ctx, File outDir, String... anchors) throws Exception {
        DB d = open(ctx);
        try {
            String convId = resolveConversation(d, anchors);
            if (convId == null) throw new Err("没有找到任何会话");
            return writeOne(ctx, outDir, d, convId);
        } finally {
            close(d);
        }
    }

    public static String exportConvTo(Context ctx, File outDir, String convId) throws Exception {
        DB d = open(ctx);
        try {
            return writeOne(ctx, outDir, d, convId);
        } finally {
            close(d);
        }
    }

    /** 返回最近的会话列表，元素为 {conversationId, name} */
    public static List<String[]> recent(Context ctx, int limit) {
        List<String[]> out = new ArrayList<String[]>();
        DB d = null;
        try {
            d = open(ctx);
            String ord = d.cUpd != null ? "\"" + d.cUpd + "\" DESC" : "rowid DESC";
            Cursor c = q(d, "SELECT \"" + d.cConv + "\", \"" + d.cName + "\" FROM \"" + d.convTable
                    + "\" ORDER BY " + ord + " LIMIT " + limit, null);
            try {
                while (c.moveToNext()) {
                    String id = safe(c.getString(0));
                    String nm = safe(c.getString(1));
                    if (id != null) out.add(new String[]{id, nm == null ? ("会话 " + id) : nm});
                }
            } finally {
                c.close();
            }
        } catch (Throwable t) {
            android.util.Log.e("DoubaoTextMod", "recent failed: " + t);
        } finally {
            close(d);
        }
        return out;
    }

    /** 全部会话（按最近更新排序），元素为 {conversationId, name} */
    public static List<String[]> allConvs(Context ctx) {
        List<String[]> out = new ArrayList<String[]>();
        DB d = null;
        try {
            d = open(ctx);
            String ord = d.cUpd != null ? "\"" + d.cUpd + "\" DESC" : "rowid DESC";
            Cursor c = q(d, "SELECT \"" + d.cConv + "\", \"" + d.cName + "\" FROM \"" + d.convTable
                    + "\" ORDER BY " + ord, null);
            try {
                while (c.moveToNext()) {
                    String id = safe(c.getString(0));
                    String nm = safe(c.getString(1));
                    if (id != null) out.add(new String[]{id, nm == null ? ("会话 " + id) : nm});
                }
            } finally {
                c.close();
            }
            for (int i = 0; i < out.size(); i++) {
                String nm = out.get(i)[1];
                if ("豆包".equals(nm) || "豆包 ".equals(nm)) {
                    String[] hit = out.remove(i);
                    out.add(0, hit);
                    break;
                }
            }
        } catch (Throwable t) {
            android.util.Log.e("DoubaoTextMod", "allConvs failed: " + t);
        } finally {
            close(d);
        }
        return out;
    }

    /** 最近会话里可读的文本消息（新的在前），元素 {id, 文本}，用于长按选词修改 */
    public static List<String[]> latestTexts(Context ctx, int limit) {
        List<String[]> out = new ArrayList<String[]>();
        DB d = null;
        try {
            d = open(ctx);
            String convId = latestConversation(d);
            if (convId == null) return out;
            List<String> ids = new ArrayList<String>();
            String where = "\"" + d.cConv + "\"=?";
            if (d.cStatus != null) where += " AND \"" + d.cStatus + "\" NOT IN (14,20,24)";
            if (d.cThread != null) where += " AND (\"" + d.cThread + "\"='' OR \"" + d.cThread + "\" IS NULL)";
            String order = d.cIdx != null ? "\"" + d.cIdx + "\" DESC" : "rowid DESC";
            Cursor c = q(d, "SELECT \"" + d.cPk + "\" FROM \"" + d.msgTable + "\" WHERE " + where
                    + " ORDER BY " + order + " LIMIT " + limit, new String[]{convId});
            try {
                while (c.moveToNext()) {
                    String id = safe(c.getString(0));
                    if (id != null) ids.add(id);
                }
            } finally {
                c.close();
            }
            for (String id : ids) {
                String raw = readContent(d, id);
                if (raw == null) continue;
                String body = render(raw, new java.util.LinkedHashSet<String>());
                if (body == null) continue;
                body = body.trim();
                if (body.length() < 2) continue;
                out.add(new String[]{id, body});
            }
        } catch (Throwable t) {
            android.util.Log.e("DoubaoTextMod", "latestTexts failed: " + t);
        } finally {
            close(d);
        }
        return out;
    }

    /** 文件名主干：优先用会话名，去掉非法字符；没有名字就用 id 尾部 */
    private static String fileBase(String name, String convId) {
        String base = name == null ? "" : name.trim();
        base = base.replaceAll("[\\\\/:*?\"<>|\r\n\t]", "_").replaceAll("\\s+", "_");
        while (base.startsWith("_")) base = base.substring(1);
        if (base.length() == 0) {
            String s = convId == null ? "" : convId;
            base = "会话_" + (s.length() > 8 ? s.substring(s.length() - 8) : s);
        }
        if (base.length() > 40) base = base.substring(0, 40);
        return base;
    }

    private static String writeOne(Context ctx, File outDir, DB d, String convId) throws Exception {
            StringBuilder sb = new StringBuilder();
            Set<String> mem = new LinkedHashSet<>();
            sb.append("# 豆包会话导出\n\n");
            sb.append("- 导出时间：").append(TIME_FMT.format(new Date())).append("\n");
            sb.append("- 会话 ID：").append(convId).append("\n");
            String name = conversationName(d, convId);
            if (name != null) sb.append("- 会话名称：").append(name).append("\n");
            String ms = memoryState(d);
            if (ms != null) sb.append("- 记忆功能：").append(ms).append("\n");
            sb.append("\n---\n\n");

            int n = appendMessages(d, convId, sb, mem);
            sb.append("\n> 共 ").append(n).append(" 条消息\n");
            appendMemory(ctx, sb, mem);

            return writeOut(ctx, outDir, fileBase(name, convId), sb.toString());
    }

    public static String exportAllTo(Context ctx, File outDir) throws Exception {
        DB d = open(ctx);
        try {
            List<String> convs = new ArrayList<>();
            String order = d.cUpd != null ? "\"" + d.cUpd + "\" DESC" : "rowid DESC";
            Cursor c = q(d, "SELECT \"" + d.cConv + "\" FROM \"" + d.convTable + "\" ORDER BY " + order, null);
            while (c.moveToNext()) {
                String id = safe(c.getString(0));
                if (id != null) convs.add(id);
            }
            c.close();
            if (convs.isEmpty()) throw new Err("im_conversation 里没有会话");

            StringBuilder sb = new StringBuilder();
            Set<String> mem = new LinkedHashSet<>();
            sb.append("# 豆包全量上下文导出\n\n");
            sb.append("- 导出时间：").append(TIME_FMT.format(new Date())).append("\n");
            sb.append("- 会话数：").append(convs.size()).append("\n\n");

            int total = 0;
            int i = 0;
            for (String id : convs) {
                i++;
                String name = conversationName(d, id);
                sb.append("## ").append(i).append(". ").append(name != null ? name : "会话 " + id).append("\n\n");
                sb.append("- 会话 ID：").append(id).append("\n\n");
                int n = appendMessages(d, id, sb, mem);
                total += n;
                sb.append("\n> 本会话 ").append(n).append(" 条\n\n---\n\n");
            }
            sb.append("\n> 合计 ").append(total).append(" 条消息，").append(convs.size()).append(" 个会话\n");
            appendMemory(ctx, sb, mem);

            return writeOut(ctx, outDir, "全部会话", sb.toString());
        } finally {
            close(d);
        }
    }

    public static File dir(Context ctx) {
        File d = ctx.getExternalFilesDir("DoubaoExport");
        if (d == null) d = new File(ctx.getFilesDir(), "DoubaoExport");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ---------------- DB ----------------

    private static class Err extends Exception {
        Err(String m) { super(m); }
    }

    private static class DB {
        SQLiteDatabase db;
        Object wcdb;

        String msgTable, convTable;
        String cConv, cIdx, cUser, cTime, cContent, cStatus, cThread, cName, cUpd, cPk;
    }

    private static File pickDb(Context ctx) {
        File dir = new File(ctx.getApplicationInfo().dataDir, "databases");
        File best = null, any = null;
        File[] fs = dir.listFiles();
        if (fs == null) return null;
        for (File f : fs) {
            String n = f.getName();
            if (!f.isFile()) continue;
            if (n.endsWith("-wal") || n.endsWith("-shm") || n.endsWith("-journal")) continue;
            if (n.startsWith("im_database")) {
                if (best == null || f.length() > best.length()) best = f;
                continue;
            }
            if (n.endsWith(".db")) {
                if (any == null || f.length() > any.length()) any = f;
            }
        }
        File r = best != null ? best : any;
        android.util.Log.e("DoubaoTextMod", "pickDb -> " + r);
        return r;
    }

    private static DB open(Context ctx) throws Exception {
        File src = pickDb(ctx);
        if (src == null) throw new Err("找不到 im_database 数据库");

        Throwable last = null;
        try {
            DB d = wrapWcdb(src);
            android.util.Log.e("DoubaoTextMod", "db via wcdb ok: " + src.getName());
            return d;
        } catch (Throwable t) {
            last = t;
            android.util.Log.e("DoubaoTextMod", "wcdb failed: " + t);
        }
        try {
            DB d = wrap(SQLiteDatabase.openDatabase(src.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY));
            android.util.Log.e("DoubaoTextMod", "db via framework ok");
            return d;
        } catch (Throwable t) {
            last = t;
            android.util.Log.e("DoubaoTextMod", "framework failed: " + t);
        }

        throw new Err("打不开数据库：" + (last == null ? "unknown" : String.valueOf(last.getMessage())));
    }

    private static DB wrapWcdb(File f) throws Exception {
        try {
            Class<?> c = Class.forName("com.tencent.wcdb.compat.SQLiteDatabase", true, Export.class.getClassLoader());
            Object db = c.getMethod("openDatabase", String.class).invoke(null, f.getAbsolutePath());
            if (db == null) return null;
            DB d = new DB();
            d.wcdb = db;
            fill(d);
            return d;
        } catch (Exception e) {
            throw e;
        }
    }

    private static Cursor q(DB d, String sql, String[] args) {
        if (d.wcdb != null) {
            try {
                Object r = d.wcdb.getClass()
                        .getMethod("rawQuery", String.class, Object[].class)
                        .invoke(d.wcdb, sql, args == null ? null : new Object[]{args});
                return (Cursor) r;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
        return d.db.rawQuery(sql, args);
    }

    private static File copyToCache(Context ctx, File src) throws Exception {
        File dir = new File(ctx.getCacheDir(), "dbexport");
        if (!dir.exists()) dir.mkdirs();
        File dst = new File(dir, src.getName());
        copyFile(src, dst);
        copyFile(new File(src.getAbsolutePath() + "-wal"), new File(dst.getAbsolutePath() + "-wal"));
        copyFile(new File(src.getAbsolutePath() + "-shm"), new File(dst.getAbsolutePath() + "-shm"));
        return dst;
    }

    private static void copyFile(File a, File b) throws Exception {
        if (!a.exists()) return;
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(a);
            out = new FileOutputStream(b);
            byte[] buf = new byte[1 << 16];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
            try { if (out != null) out.close(); } catch (Throwable ignored) { }
        }
    }

    private static DB wrap(SQLiteDatabase db) throws Exception {
        DB d = new DB();
        d.db = db;
        fill(d);
        return d;
    }

    private static void fill(DB d) throws Exception {
        List<String> tables = new ArrayList<>();
        Cursor c = q(d, "SELECT name FROM sqlite_master WHERE type='table'", null);
        while (c.moveToNext()) {
            String n = c.getString(0);
            if (n != null) tables.add(n);
        }
        c.close();
        if (tables.isEmpty()) throw new Err("数据库里没有表");

        d.msgTable = pick(tables, "message");
        d.convTable = pick(tables, "conversation");
        if (d.msgTable == null) throw new Err("没有消息表，现有：" + tables);
        if (d.convTable == null) throw new Err("没有会话表，现有：" + tables);

        List<String> mcols = columns(d, d.msgTable);
        List<String> ccols = columns(d, d.convTable);

        d.cConv = first(mcols, "conversation");
        d.cPk = first(mcols, "local_message_id");
        if (d.cPk == null) d.cPk = first(mcols, "message_id");
        if (d.cPk == null) d.cPk = "rowid";
        d.cIdx = first(mcols, "local_index");
        if (d.cIdx == null) d.cIdx = first(mcols, "index");
        d.cUser = first(mcols, "user_type");
        if (d.cUser == null) d.cUser = first(mcols, "role");
        d.cTime = first(mcols, "create_time");
        if (d.cTime == null) d.cTime = first(mcols, "timestamp");
        d.cContent = first(mcols, "content");
        if (d.cContent == null) d.cContent = first(mcols, "body");
        d.cStatus = first(mcols, "status");
        d.cThread = first(mcols, "thread_id");

        d.cName = first(ccols, "name");
        if (d.cName == null) d.cName = first(ccols, "title");
        d.cUpd = first(ccols, "update_time");
        if (d.cUpd == null) d.cUpd = first(ccols, "create_time");

        if (d.cConv == null || d.cContent == null) throw new Err("消息表字段不认识：" + mcols);
    }

    private static String pick(List<String> tables, String kw) {
        String hit = null;
        for (String t : tables) {
            String l = t.toLowerCase(Locale.ROOT);
            if (l.contains("fts") || l.contains("search") || l.contains("index") || l.contains("docsize")
                    || l.contains("segdir") || l.contains("segments") || l.contains("stat")) continue;
            if (!l.contains(kw)) continue;
            if (hit == null || (t.startsWith("im_") && !hit.startsWith("im_"))) hit = t;
        }
        return hit;
    }

    private static List<String> columns(DB d, String table) {
        List<String> out = new ArrayList<>();
        Cursor c = q(d, "PRAGMA table_info(\"" + table + "\")", null);
        while (c.moveToNext()) {
            String n = c.getString(c.getColumnIndexOrThrow("name"));
            if (n != null) out.add(n);
        }
        c.close();
        return out;
    }

    private static String first(List<String> cols, String kw) {
        for (String c : cols) {
            if (c.equalsIgnoreCase(kw)) return c;
        }
        for (String c : cols) {
            if (c.toLowerCase(Locale.ROOT).contains(kw)) return c;
        }
        return null;
    }

    private static void close(DB d) {
        if (d == null) return;
        try {
            if (d.wcdb != null) d.wcdb.getClass().getMethod("close").invoke(d.wcdb);
        } catch (Throwable ignored) { }
        try { if (d.db != null) d.db.close(); } catch (Throwable ignored) { }
    }

    private static String safe(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.length() == 0 ? null : s;
    }

    // ---------------- 查询 ----------------

    private static String findByText(DB d, String text) {
        try {
            Cursor c = q(d, "SELECT \"" + d.cConv + "\" FROM \"" + d.msgTable +
                    "\" WHERE instr(\"" + d.cContent + "\", ?) > 0 LIMIT 1", new String[]{text});
            try {
                if (c.moveToFirst()) return safe(c.getString(0));
            } finally { c.close(); }
        } catch (Throwable ignored) { }
        return null;
    }

    private static String latestConversation(DB d) {
        try {
            String ord = d.cUpd != null ? "\"" + d.cUpd + "\" DESC" : "rowid DESC";
            Cursor c = q(d, "SELECT \"" + d.cConv + "\" FROM \"" + d.convTable +
                    "\" ORDER BY " + ord + " LIMIT 1", null);
            try {
                if (c.moveToFirst()) return safe(c.getString(0));
            } finally { c.close(); }
        } catch (Throwable ignored) { }
        return null;
    }

    private static String conversationName(DB d, String id) {
        try {
            Cursor c = q(d, "SELECT \"" + d.cName + "\" FROM \"" + d.convTable +
                    "\" WHERE \"" + d.cConv + "\"=? LIMIT 1", new String[]{id});
            try {
                if (c.moveToFirst()) return safe(c.getString(0));
            } finally { c.close(); }
        } catch (Throwable ignored) { }
        return null;
    }

    private static int appendMessages(DB d, String convId, StringBuilder sb, Set<String> mem) {
        int n = 0;
        List<String[]> rows = new ArrayList<String[]>();
        Cursor c = null;
        try {
            String where = "\"" + d.cConv + "\"=?";
            if (d.cStatus != null) where += " AND \"" + d.cStatus + "\" NOT IN (14,20,24)";
            if (d.cThread != null) where += " AND (\"" + d.cThread + "\"='' OR \"" + d.cThread + "\" IS NULL)";
            String order = d.cIdx != null ? "\"" + d.cIdx + "\" ASC" : "rowid ASC";

            String cols = "\"" + d.cPk + "\"";
            if (d.cUser != null) cols += ", \"" + d.cUser + "\"";
            if (d.cTime != null) cols += ", \"" + d.cTime + "\"";
            c = q(d, "SELECT DISTINCT " + cols + " FROM \"" + d.msgTable + "\" WHERE " + where
                    + " ORDER BY " + order, new String[]{convId});
            while (c.moveToNext()) {
                String mid = safe(c.getString(0));
                if (mid == null) continue;
                String who = "豆包";
                if (d.cUser != null) {
                    try { if ("1".equals(c.getString(1))) who = "我"; } catch (Throwable ignored) { }
                }
                String time = "";
                if (d.cTime != null) {
                    try {
                        int ti = d.cUser != null ? 2 : 1;
                        long v = c.getLong(ti);
                        if (v > 0) {
                            if (v < 100000000000L) v *= 1000L;
                            time = TIME_FMT.format(new Date(v));
                        }
                    } catch (Throwable ignored) { }
                }
                rows.add(new String[]{mid, who, time});
            }
        } catch (Throwable t) {
            sb.append("> 读取消息列表失败：").append(t).append("\n\n");
        } finally {
            try { if (c != null) c.close(); } catch (Throwable ignored) { }
        }

        for (String[] row : rows) {
            String raw = readContent(d, row[0]);
            if (raw == null || raw.length() == 0) continue;
            String body = render(raw, mem);
            if (body == null || body.trim().length() == 0) continue;
            n++;
            sb.append("### ").append(row[1]);
            if (row[2].length() > 0) sb.append(" · ").append(row[2]);
            sb.append("\n\n").append(body.trim()).append("\n\n");
        }
        return n;
    }

    /** 完整读一条消息的 content；CursorWindow 装不下就按 20 万字符分块拼回来，不截断 */
    private static String readContent(DB d, String mid) {
        try {
            Cursor c = q(d, "SELECT \"" + d.cContent + "\" FROM \"" + d.msgTable
                    + "\" WHERE \"" + d.cPk + "\"=? LIMIT 1", new String[]{mid});
            try {
                if (c.moveToFirst()) {
                    String v = c.getString(0);
                    if (v != null) return v;
                }
            } finally {
                c.close();
            }
        } catch (Throwable tooBig) {
            android.util.Log.e("DoubaoTextMod", "chunked read for " + mid + ": " + tooBig);
        }

        int total = 0;
        try {
            Cursor c = q(d, "SELECT length(\"" + d.cContent + "\") FROM \"" + d.msgTable
                    + "\" WHERE \"" + d.cPk + "\"=? LIMIT 1", new String[]{mid});
            try { if (c.moveToFirst()) total = c.getInt(0); } finally { c.close(); }
        } catch (Throwable ignored) { }
        if (total <= 0) return null;

        StringBuilder out = new StringBuilder(total);
        int chunk = 200000;
        for (int off = 1; off <= total; off += chunk) {
            try {
                Cursor c = q(d, "SELECT substr(\"" + d.cContent + "\", " + off + ", " + chunk + ") FROM \""
                        + d.msgTable + "\" WHERE \"" + d.cPk + "\"=? LIMIT 1", new String[]{mid});
                try {
                    if (c.moveToFirst()) out.append(c.getString(0));
                } finally {
                    c.close();
                }
            } catch (Throwable t) {
                break;
            }
        }
        return out.length() == 0 ? null : out.toString();
    }

    // ---------------- 内容解析 ----------------

    private static String render(String raw, Set<String> mem) {
        String s = raw.trim();
        if (!s.startsWith("[") && !s.startsWith("{")) return s;

        List<String> parts = new ArrayList<>();
        try {
            if (s.startsWith("[")) {
                JSONArray arr = new JSONArray(s);
                for (int i = 0; i < arr.length(); i++) {
                    Object o = arr.opt(i);
                    if (o instanceof JSONObject) oneBlock((JSONObject) o, parts, mem);
                }
            } else {
                JSONObject obj = new JSONObject(s);
                oneBlock(obj, parts, mem);
                JSONArray arr = obj.optJSONArray("blocks");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    Object o = arr.opt(i);
                    if (o instanceof JSONObject) oneBlock((JSONObject) o, parts, mem);
                }
            }
        } catch (Throwable t) {
            return s;
        }
        try {
            if (s.startsWith("[")) {
                JSONArray arr2 = new JSONArray(s);
                for (int i = 0; i < arr2.length(); i++) {
                    Object o = arr2.opt(i);
                    if (o instanceof JSONObject) memRaw((JSONObject) o, mem, 0);
                }
            } else {
                JSONObject obj2 = new JSONObject(s);
                memRaw(obj2, mem, 0);
            }
        } catch (Throwable ignored) { }

        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null) continue;
            p = p.trim();
            if (p.length() == 0) continue;
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(p);
        }
        return sb.toString();
    }

    private static boolean isToolBlock(int type) {
        return type == 10019   // 文件操作
                || type == 10024 // 通用工具调用
                || type == 10025 // 搜索结果
                || type == 10068 // 工具等待
                || type == 10063 // 本地文件
                || type == 10083 // 代码执行
                || type == 10067; // lynx 卡片
    }

    private static void oneBlock(JSONObject blk, List<String> parts, Set<String> mem) {
        int type = blk.optInt("block_type", blk.optInt("type", -1));
        if (isToolBlock(type)) return;

        JSONObject ctl = blk.optJSONObject("control_info");
        if (ctl != null && ctl.has("is_visible") && !ctl.optBoolean("is_visible", true)) return;

        JSONObject c = blk.optJSONObject("content");
        if (c == null) c = blk;

        switch (type) {
            case 10091: // 耗时
                return;
            case 10068: // 工具等待状态
                return;
            case 10040: { // 思考
                JSONObject th = c.optJSONObject("thinking_block");
                if (th != null) {
                    String t = th.optString("finish_title", th.optString("streaming_title", ""));
                    if (t.trim().length() > 0) parts.add("*思考：" + t.trim() + "*");
                }
                return;
            }
            case 10000: {
                JSONObject tb = c.optJSONObject("text_block");
                if (tb != null) add(tb.optString("text", ""), parts);
                else scoop(c, parts, mem, 0);
                return;
            }
            case 10019: { // 文件操作（工具返回，可能巨大）
                JSONObject fo = c.optJSONObject("file_operation_block");
                if (fo != null) {
                    String res = "";
                    JSONObject dc = fo.optJSONObject("display_content");
                    if (dc != null) res = dc.optString("result", "");
                    if (res.trim().length() == 0) res = fo.optString("content", "");
                    String head = fo.optString("file_name", fo.optString("name", ""));
                    parts.add("> 文件操作" + (head.length() > 0 ? "：" + head : "") +
                            (res.trim().length() > 0 ? "\n\n" + fence(clip(res, 1200)) : ""));
                } else {
                    scoop(c, parts, mem, 0);
                }
                return;
            }
            case 10024: { // 通用工具调用
                JSONObject g = c.optJSONObject("generic_tool_block");
                if (g != null) {
                    String name = g.optString("tool_name", g.optString("name", ""));
                    JSONObject hd = g.optJSONObject("header");
                    String sum = hd != null ? hd.optString("summary", "") : "";
                    parts.add("> 工具调用：" + (name.length() > 0 ? name : "unknown") +
                            (sum.length() > 0 ? "（" + sum + "）" : ""));
                }
                return;
            }
            case 10056:
            case 10050: { // 引用
                JSONObject rb = c.optJSONObject("reference_block");
                if (rb != null) {
                    JSONObject txt = rb.optJSONObject("text");
                    String t = txt != null ? txt.optString("text", "") : rb.optString("text", "");
                    if (t.trim().length() > 0) parts.add("> 引用：" + clip(t.trim(), 600));
                }
                return;
            }
            case 10030: { // 产物
                JSONObject ab = c.optJSONObject("artifact_block");
                if (ab != null) {
                    String b = ab.optString("brief", ab.optString("artifact_topic", ""));
                    if (b.trim().length() > 0) parts.add("> 产物：" + clip(b.trim(), 300));
                } else {
                    scoop(c, parts, mem, 0);
                }
                return;
            }
            case 10052: { // 附件
                JSONObject at = c.optJSONObject("attachment_block");
                JSONArray arr = at != null ? at.optJSONArray("attachments") : null;
                int cnt = arr != null ? arr.length() : 0;
                parts.add("> 附件：" + cnt + " 个");
                return;
            }
            case 10063: { // 本地文件
                JSONObject lf = c.optJSONObject("local_file_block");
                if (lf != null) {
                    String name = lf.optString("name", lf.optString("path", ""));
                    if (name.trim().length() > 0) parts.add("> 本地文件：" + name.trim());
                }
                return;
            }
            case 10020: { // 文件
                JSONObject fb = c.optJSONObject("file_block");
                if (fb != null) {
                    String name = fb.optString("name", fb.optString("file_name", ""));
                    if (name.trim().length() > 0) parts.add("> 文件：" + name.trim());
                }
                return;
            }
            case 10083: { // 代码执行
                JSONObject cc = c.optJSONObject("cua_code_block");
                if (cc != null) {
                    String code = cc.optString("content", "");
                    if (code.trim().length() > 0) parts.add("> 代码执行\n\n" + fence(clip(code, 800)));
                }
                return;
            }
            case 10025: { // 搜索结果
                JSONObject sr = c.optJSONObject("search_query_result_block");
                if (sr != null) {
                    String q = sr.optString("query", sr.optString("search_query", ""));
                    scoop(sr, parts, mem, 0);
                    if (q.trim().length() > 0 && parts.isEmpty()) parts.add("> 搜索：" + clip(q.trim(), 200));
                } else {
                    scoop(c, parts, mem, 0);
                }
                return;
            }
            default:
                scoop(c, parts, mem, 0);
        }
    }

    private static final String[] ALLOW = {
            "text", "summary", "title", "sub_title", "subtitle", "name", "desc", "description",
            "brief", "guide_text", "finish_title", "memory_tip_title", "memory_tip_sub_title",
            "memoryTipTitle", "memoryTipSubTitle"
    };

    private static void scoop(JSONObject o, List<String> parts, Set<String> mem, int depth) {
        if (depth > 3) return;
        try {
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (k.equals("pc_event_block") || k.equals("icon_url") || k.equals("icon_url_dark")) continue;
                Object v = o.opt(k);
                if (v instanceof String) {
                    String s = ((String) v).trim();
                    if (s.length() == 0 || s.length() > 4000) continue;
                    if (s.startsWith("http") || s.startsWith("data:")) continue;
                    String lk = k.toLowerCase(Locale.ROOT);
                    if (lk.contains("memory_tip")) {
                        mem.add(s);
                        add(s, parts);
                    } else if (allowed(lk)) {
                        add(s, parts);
                    }
                } else if (v instanceof JSONObject) {
                    scoop((JSONObject) v, parts, mem, depth + 1);
                } else if (v instanceof JSONArray) {
                    JSONArray a = (JSONArray) v;
                    for (int i = 0; i < a.length(); i++) {
                        Object e = a.opt(i);
                        if (e instanceof String) add((String) e, parts);
                        else if (e instanceof JSONObject) scoop((JSONObject) e, parts, mem, depth + 1);
                    }
                }
            }
        } catch (Throwable ignored) { }
    }

    /** 裸扫描：任何 key 名里带 memory_tip / memory_content 的字符串都收进来，不受 block 类型过滤影响 */
    private static void memRaw(JSONObject o, Set<String> mem, int depth) {
        if (depth > 6) return;
        try {
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = o.opt(k);
                String lk = k.toLowerCase(Locale.ROOT);
                if (v instanceof String) {
                    String str = ((String) v).trim();
                    if (str.length() == 0 || str.length() > 2000) continue;
                    if (str.startsWith("http") || str.startsWith("data:")) continue;
                    if (lk.contains("memory_tip") || lk.contains("memory_content")
                            || lk.equals("memory") || lk.contains("memory_text")) {
                        mem.add(str);
                    }
                } else if (v instanceof JSONObject) {
                    memRaw((JSONObject) v, mem, depth + 1);
                } else if (v instanceof JSONArray) {
                    JSONArray a = (JSONArray) v;
                    for (int i = 0; i < a.length(); i++) {
                        Object e = a.opt(i);
                        if (e instanceof JSONObject) memRaw((JSONObject) e, mem, depth + 1);
                        else if (e instanceof String) {
                            String str = ((String) e).trim();
                            if (str.length() > 0 && str.length() <= 2000 && lk.contains("memor")) mem.add(str);
                        }
                    }
                }
            }
        } catch (Throwable ignored) { }
    }

    /** 读 im_bot 里“豆包”的记忆开关配置，给出可读状态 */
    private static String memoryState(DB d) {
        try {
            Cursor c = q(d, "SELECT name, bot_memory_config FROM im_bot", null);
            try {
                while (c.moveToNext()) {
                    String nm = safe(c.getString(0));
                    String cfg = c.getString(1);
                    if (nm == null || !nm.contains("豆包") || cfg == null || cfg.length() == 0) continue;
                    JSONObject o = new JSONObject(cfg);
                    boolean on = o.optBoolean("enable_bot_memory", false);
                    int lim = o.optInt("bot_memory_cnt_limit", 0);
                    return on ? ("开启（上限 " + lim + " 条）") : "关闭";
                }
            } finally { c.close(); }
        } catch (Throwable ignored) { }
        return null;
    }

    private static boolean allowed(String k) {
        for (String a : ALLOW) if (a.equals(k)) return true;
        return false;
    }

    private static void add(String s, List<String> parts) {
        if (s == null) return;
        s = s.trim();
        if (s.length() == 0) return;
        if (!parts.contains(s)) parts.add(s);
    }

    private static String clip(String s, int n) {
        return s.length() <= n ? s : s.substring(0, n) + "\n…（已截断，共 " + s.length() + " 字）";
    }

    private static String fence(String s) {
        return "```\n" + s.replace("```", "ʼʼʼ") + "\n```";
    }

    private static void appendMemory(Context ctx, StringBuilder sb, Set<String> mem) {
        JSONObject snap = MemoryProbe.snapshot(ctx);
        int count = snap == null ? 0 : snap.optInt("count", 0);
        JSONArray arr = snap == null ? null : snap.optJSONArray("items");
        if (count > 0 && arr != null && arr.length() > 0) {
            sb.append("\n## 记忆片段（共 ").append(arr.length()).append(" 条）\n\n");
            sb.append("> 豆包的记忆存放在服务端，这里是模块随 App 同步时抓到的本地缓存，按记忆写入时间排列。\n");
            long upd = snap.optLong("updated", 0);
            if (upd > 0) sb.append("> 缓存同步时间：").append(TIME_FMT.format(new Date(upd))).append("\n\n");
            else sb.append("\n");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String content = o.optString("content", "");
                String date = o.optString("date", null);
                String id = o.optString("id", null);
                sb.append(i + 1).append(". ");
                if (date != null && date.length() > 0) sb.append("`").append(date).append("` ");
                sb.append(content.replace("\r", "")).append("\n");
                if (id != null && id.length() > 0) sb.append("   （记忆 ID：").append(id).append("）\n");
            }
            sb.append("\n");
            return;
        }
        if (!mem.isEmpty()) {
            sb.append("\n## 记忆片段（共 ").append(mem.size()).append(" 条）\n\n");
            int i = 1;
            for (String m : mem) sb.append(i++).append(". ").append(m).append("\n");
            sb.append("\n");
            return;
        }
        sb.append("\n## 记忆片段\n\n");
        sb.append("> 本次没有读到本地缓存的记忆列表。豆包的记忆存在服务端，导出前请在豆包内打开一次「记忆」页，等列表加载完成后回到这里重新导出即可带出全部记忆。\n");
    }

    private static String writeOut(Context ctx, File outDir, String base, String content) throws Exception {
        File out = new File(outDir, base + "_" + FILE_FMT.format(new Date()) + ".md");
        File def = dir(ctx);
        Throwable err = null;
        try {
            if (!outDir.exists() && !outDir.mkdirs()) throw new Err("无法创建目录：" + outDir);
            write(out, content);
        } catch (Throwable t) {
            err = t;
            File fb = new File(def, out.getName());
            write(fb, content);
            if (!outDir.getAbsolutePath().equals(def.getAbsolutePath())) {
                String cmd = "mkdir -p '" + outDir.getAbsolutePath() + "' && cp '" + fb.getAbsolutePath()
                        + "' '" + out.getAbsolutePath() + "' && chmod 644 '" + out.getAbsolutePath() + "'";
                try {
                    Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", cmd});
                    p.waitFor();
                } catch (Throwable ignored) { }
            }
            if (!out.exists()) throw new Err("写不进 " + outDir + "：" + err.getMessage());
        }
        android.util.Log.e("DoubaoTextMod", "export ok: " + out.getAbsolutePath() + " " + content.length() + " chars");
        return out.getAbsolutePath();
    }

    private static void write(File f, String content) throws Exception {
        FileOutputStream fos = new FileOutputStream(f);
        OutputStreamWriter w = null;
        try {
            w = new OutputStreamWriter(fos, "UTF-8");
            w.write(content);
            w.flush();
        } finally {
            try { if (w != null) w.close(); } catch (Throwable ignored) { }
            try { fos.close(); } catch (Throwable ignored) { }
        }
    }
}
