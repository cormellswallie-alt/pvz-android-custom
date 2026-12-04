/*
 * Java port of scripts/make-compat-overrides.py.
 * Automatically detects non-1.2.0.1073 GOTY main.pak (e.g. Chinese GOTY 1.1.0.1056 or Steam 1.2.0.1096)
 * and generates properties/pvz-portable.xml so Almanac descriptions, Restart button, and Dave's sell price render properly.
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package io.github.wszqkzqk.pvzportable;

import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CompatOverrideGenerator {
    private static final String TAG = "PvzCompatGen";
    private static final byte XOR_KEY = (byte) 0xF7;

    private CompatOverrideGenerator() {}

    public static final class Result {
        public final boolean generated;
        public final int overrideCount;
        public final String message;

        public Result(boolean generated, int overrideCount, String message) {
            this.generated = generated;
            this.overrideCount = overrideCount;
            this.message = message;
        }
    }

    public static Result generateIfNeeded(File gameDir, boolean force) {
        if (gameDir == null) return new Result(false, 0, "目录不可用");
        File pakFile = new File(gameDir, "main.pak");
        File outFile = new File(new File(gameDir, "properties"), "pvz-portable.xml");

        if (!pakFile.exists()) {
            return new Result(false, 0, "未找到 main.pak");
        }
        if (outFile.exists() && !force) {
            return new Result(false, 0, "兼容补丁已存在");
        }

        try {
            Map<String, String> strings = loadStringsFromPak(pakFile);
            if (strings == null) {
                return new Result(false, 0, "未在 main.pak 中找到 LawnStrings.txt");
            }
            Map<String, String> overrides = buildOverrides(strings);
            if (overrides.isEmpty()) {
                return new Result(false, 0, "当前资源为原生 1.2.0.1073 格式，无需额外补丁");
            }
            writeXml(overrides, outFile);
            Log.i(TAG, "Generated " + overrides.size() + " compatibility text overrides to " + outFile);
            return new Result(true, overrides.size(), "已自动生成 " + overrides.size() + " 条中文/年度版兼容文本补丁");
        } catch (Exception e) {
            Log.w(TAG, "Compat override check skipped: " + e.getMessage());
            return new Result(false, 0, "兼容检测跳过：" + e.getMessage());
        }
    }

    private static byte[] readXor(RandomAccessFile raf, int len) throws IOException {
        byte[] buf = new byte[len];
        raf.readFully(buf);
        for (int i = 0; i < len; i++) {
            buf[i] = (byte) (buf[i] ^ XOR_KEY);
        }
        return buf;
    }

    private static int readLeInt(byte[] b) {
        return (b[0] & 0xFF)
                | ((b[1] & 0xFF) << 8)
                | ((b[2] & 0xFF) << 16)
                | ((b[3] & 0xFF) << 24);
    }

    private static Map<String, String> loadStringsFromPak(File pakFile) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(pakFile, "r")) {
            byte[] magic = readXor(raf, 4);
            if ((magic[0] & 0xFF) != 0xC0 || (magic[1] & 0xFF) != 0x4A
                    || (magic[2] & 0xFF) != 0xC0 || (magic[3] & 0xFF) != 0xBA) {
                throw new IOException("无效的 main.pak 文件头");
            }
            int version = readLeInt(readXor(raf, 4));
            if (version != 0) {
                throw new IOException("不支持的 main.pak 版本: " + version);
            }

            long targetRelOffset = -1;
            int targetSize = 0;
            long dataOffset = 0;

            while (true) {
                int flags = readXor(raf, 1)[0] & 0xFF;
                if ((flags & 0x80) != 0) break;
                int nameLen = readXor(raf, 1)[0] & 0xFF;
                String name = new String(readXor(raf, nameLen), StandardCharsets.UTF_8);
                int size = readLeInt(readXor(raf, 4));
                raf.skipBytes(8); // filetime
                String norm = name.replace('\\', '/').toLowerCase(Locale.ROOT);
                if ("properties/lawnstrings.txt".equals(norm)) {
                    targetRelOffset = dataOffset;
                    targetSize = size;
                }
                dataOffset += (size & 0xFFFFFFFFL);
            }

            if (targetRelOffset < 0 || targetSize <= 0) {
                return null;
            }

            long dataStart = raf.getFilePointer();
            raf.seek(dataStart + targetRelOffset);
            byte[] raw = readXor(raf, targetSize);

            String text = decodeText(raw);
            return parseLawnStrings(text);
        }
    }

    private static String decodeText(byte[] raw) {
        if (raw.length >= 2) {
            int b0 = raw[0] & 0xFF;
            int b1 = raw[1] & 0xFF;
            if ((b0 == 0xFF && b1 == 0xFE) || (b0 == 0xFE && b1 == 0xFF)) {
                return new String(raw, StandardCharsets.UTF_16);
            }
        }
        if (raw.length >= 3 && (raw[0] & 0xFF) == 0xEF && (raw[1] & 0xFF) == 0xBB && (raw[2] & 0xFF) == 0xBF) {
            return new String(raw, 3, raw.length - 3, StandardCharsets.UTF_8);
        }
        String utf8 = new String(raw, StandardCharsets.UTF_8);
        if (!utf8.contains("\uFFFD")) {
            return utf8;
        }
        try {
            return new String(raw, Charset.forName("GB18030"));
        } catch (Exception e) {
            return new String(raw, StandardCharsets.ISO_8859_1);
        }
    }

    private static Map<String, String> parseLawnStrings(String text) {
        Map<String, String> map = new LinkedHashMap<>();
        Pattern p = Pattern.compile("\\[([^\\]]+)\\]");
        Matcher m = p.matcher(text);
        List<String> keys = new ArrayList<>();
        List<Integer> starts = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        while (m.find()) {
            keys.add(m.group(1).trim().toUpperCase(Locale.ROOT));
            starts.add(m.start());
            ends.add(m.end());
        }
        for (int i = 0; i < keys.size(); i++) {
            int valEnd = (i + 1 < keys.size()) ? starts.get(i + 1) : text.length();
            String val = text.substring(ends.get(i), valEnd).trim().replace("\r", "");
            map.put(keys.get(i), val);
        }
        return map;
    }

    private static Map<String, String> buildOverrides(Map<String, String> strings) {
        Map<String, String> overrides = new LinkedHashMap<>();
        if (!strings.containsKey("RESTART_LEVEL_BUTTON")
                || !strings.containsKey("NOT_ENCOUNTERED_YET_DESCRIPTION")
                || !strings.containsKey("CRAZY_DAVE_1700")) {
            return overrides;
        }

        String sellPrice = strings.get("CRAZY_DAVE_1700");
        if (sellPrice != null && sellPrice.contains("{SELL_PRICE}") && !sellPrice.contains("{SELL_PRICE}0")) {
            sellPrice = sellPrice.replace("{SELL_PRICE}", "{SELL_PRICE}0");
        }

        overrides.put("RESTART_LEVEL", strings.get("RESTART_LEVEL_BUTTON"));
        overrides.put("NOT_ENCOUNTERED_YET", strings.get("NOT_ENCOUNTERED_YET_DESCRIPTION"));
        if (sellPrice != null) {
            overrides.put("CRAZY_DAVE_1700", sellPrice);
        }

        List<String> headerKeys = new ArrayList<>();
        for (String k : strings.keySet()) {
            if (k.endsWith("_DESCRIPTION_HEADER")) {
                headerKeys.add(k);
            }
        }
        Collections.sort(headerKeys);
        for (String hk : headerKeys) {
            String descKey = hk.substring(0, hk.length() - "_HEADER".length());
            String descVal = strings.get(descKey);
            String headVal = strings.get(hk);
            if (descVal == null || headVal == null) continue;
            if ("ZOMBONI_DESCRIPTION".equals(descKey)) {
                overrides.put(descKey, descVal.replace("{SHORTLINE}\n", ""));
            } else {
                overrides.put(descKey, headVal + "\n" + descVal);
            }
        }
        return overrides;
    }

    private static String encodeXml(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 16);
        boolean hasSpace = false;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == ' ') {
                if (hasSpace) {
                    sb.append("&nbsp;");
                    continue;
                }
                hasSpace = true;
                sb.append(' ');
            } else {
                hasSpace = false;
                switch (c) {
                    case '<': sb.append("&lt;"); break;
                    case '&': sb.append("&amp;"); break;
                    case '>': sb.append("&gt;"); break;
                    case '"': sb.append("&quot;"); break;
                    case '\'': sb.append("&apos;"); break;
                    case '\n': sb.append("&cr;"); break;
                    default: sb.append(c); break;
                }
            }
        }
        return sb.toString();
    }

    private static void writeXml(Map<String, String> overrides, File outFile) throws IOException {
        File parent = outFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        StringBuilder sb = new StringBuilder();
        sb.append("<Properties>\n");
        for (Map.Entry<String, String> e : overrides.entrySet()) {
            sb.append("    <String id=\"").append(e.getKey()).append("\">")
              .append(encodeXml(e.getValue()))
              .append("</String>\n");
        }
        sb.append("</Properties>\n");
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            fos.flush();
        }
    }
}
