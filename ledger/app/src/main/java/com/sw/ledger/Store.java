package com.sw.ledger;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** 앱 내부 저장소: 가계부 데이터(JSON)와 문자·알림 수신 대기열. */
final class Store {
    private static final Object LOCK = new Object();
    static final String DATA = "ledger.json";
    static final String PENDING = "pending.json";

    private Store() {}

    static String read(Context c, String name) {
        synchronized (LOCK) {
            File f = new File(c.getFilesDir(), name);
            if (!f.exists()) return null;
            try (FileInputStream in = new FileInputStream(f)) {
                byte[] b = new byte[(int) f.length()];
                int off = 0;
                while (off < b.length) {
                    int n = in.read(b, off, b.length - off);
                    if (n < 0) break;
                    off += n;
                }
                return new String(b, 0, off, StandardCharsets.UTF_8);
            } catch (IOException e) {
                return null;
            }
        }
    }

    /** 임시 파일에 쓴 뒤 이름을 바꿔 저장 도중 꺼져도 데이터가 깨지지 않게 한다. */
    static boolean write(Context c, String name, String text) {
        synchronized (LOCK) {
            File dir = c.getFilesDir();
            File tmp = new File(dir, name + ".tmp");
            File dst = new File(dir, name);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            } catch (IOException e) {
                return false;
            }
            if (dst.exists()) {
                File bak = new File(dir, name + ".bak");
                if (bak.exists()) bak.delete();
                dst.renameTo(bak);
            }
            return tmp.renameTo(dst);
        }
    }

    static void addPending(Context c, String src, String pkg, String text, long ts) {
        synchronized (LOCK) {
            try {
                String cur = read(c, PENDING);
                JSONArray arr = cur == null ? new JSONArray() : new JSONArray(cur);
                // 같은 내용이 짧은 시간에 반복되면(알림 갱신 등) 한 번만 저장
                for (int i = Math.max(0, arr.length() - 20); i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    if (text.equals(o.optString("text")) && Math.abs(ts - o.optLong("ts")) < 120000) return;
                }
                JSONObject o = new JSONObject();
                o.put("src", src);
                o.put("pkg", pkg == null ? "" : pkg);
                o.put("text", text);
                o.put("ts", ts);
                arr.put(o);
                // 너무 오래 쌓이지 않도록 최근 300건만 보관
                JSONArray keep = new JSONArray();
                for (int i = Math.max(0, arr.length() - 300); i < arr.length(); i++) keep.put(arr.get(i));
                write(c, PENDING, keep.toString());
            } catch (Exception ignored) {
            }
        }
    }

    static String pullPending(Context c) {
        synchronized (LOCK) {
            String cur = read(c, PENDING);
            write(c, PENDING, "[]");
            return cur == null ? "[]" : cur;
        }
    }

    /** 결제·입출금 메시지일 가능성이 있는지 1차 확인 (개인 메시지를 저장하지 않기 위함). */
    static boolean looksFinancial(String t) {
        if (t == null || t.length() < 8 || t.length() > 600) return false;
        if (!t.matches("(?s).*\\d[\\d,]*\\s*원.*") && !t.matches("(?s).*(입금|출금)\\s*[\\d,]+.*")) return false;
        return t.contains("승인") || t.contains("결제") || t.contains("사용") || t.contains("입금")
                || t.contains("출금") || t.contains("취소") || t.contains("일시불") || t.contains("할부");
    }
}
