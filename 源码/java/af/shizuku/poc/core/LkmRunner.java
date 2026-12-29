package af.shizuku.poc.core;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 一键链路的下半部分：在已取得 uid=0 / gid=0 的 root shell 中，
 * 用 pm path 确认应用包名后，直接执行应用私有目录（/data/data/<pkg>/files/）
 * 里的 ksud 与 kernelsu.ko，不复制到 /data/local/tmp。
 *
 * <p>安全约束：内核模块与内核版本强绑定，错配 insmod 可能触发内核恐慌。
 * 因此加载前必须先比对 uname -r 与 KO 的 vermagic；不匹配绝不执行 insmod。
 *
 * <p>不刷 boot / 不动分区，重启即失效。
 */
public final class LkmRunner {

    public static final String PKG = Whitelist.PKG;
    public static final String KO = "kernelsu.ko";
    public static final String KSUD = "ksud";
    public static final String PRIVATE_DIR = "/data/data/" + PKG + "/files";
    public static final String KSUD_PATH = PRIVATE_DIR + "/" + KSUD;
    public static final String KO_PATH = PRIVATE_DIR + "/" + KO;
    public static final int MAX_ATTEMPTS = 3;

    /** 内置 kernelsu.ko 对应的目标内核版本（vermagic=4.14.193 ...）。 */
    public static final String EXPECTED_KERNEL = "4.14.193";

    public static final String REPO_CONTENTS_API =
            "https://api.github.com/repos/mcytd-trumpet/bbkroot/contents/kernelsu";
    public static final String REPO_RELEASES_API =
            "https://api.github.com/repos/mcytd-trumpet/bbkroot/releases?per_page=10";

    private static final int MAX_DOWNLOAD = 30 * 1024 * 1024;
    private static final int MAX_CANDIDATES = 12;

    /** 内核搜索的 manager 包名前缀为 com.sukisu.nova；其余为常见分支兜底。 */
    public static final String[] MANAGERS = {
            "com.sukisu.nova.ui",
            "com.sukisu.ultra",
            "com.sukisu.nova",
            "com.rikka.manager"
    };

    /** 仓库中检索到的候选 KO。 */
    public static final class KoCandidate {
        public final String name;
        public final String url;
        public final byte[] data;

        KoCandidate(String name, String url, byte[] data) {
            this.name = name;
            this.url = url;
            this.data = data;
        }
    }

    private LkmRunner() {}

    public static boolean assetsReady(Context c) {
        return hasAsset(c, KO) && hasAsset(c, KSUD);
    }

    public static String describe(Context c) {
        return "ksud " + (hasAsset(c, KSUD) ? "ok" : "缺")
                + " · ko " + (hasAsset(c, KO) ? "ok" : "缺")
                + " · 目标 " + EXPECTED_KERNEL;
    }

    public static boolean hasAsset(Context c, String name) {
        try {
            String[] list = c.getAssets().list("");
            if (list == null) return false;
            for (String s : list) if (name.equals(s)) return true;
            return false;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * 释放 ksud 与默认 kernelsu.ko 到应用私有目录 /data/data/<pkg>/files/，
     * ksud 设为 0755（可执行），供 root shell 直接调用。
     */
    public static String stage(Context c) throws IOException {
        File dir = c.getFilesDir();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建私有目录");
        File ksud = new File(dir, KSUD);
        copyAsset(c, KSUD, ksud);
        if (!ksud.setExecutable(true, false)) throw new IOException("ksud chmod 0755 失败");
        if (!ksud.setReadable(true, false)) throw new IOException("ksud chmod 失败");
        restoreBundledKo(c);
        return dir.getAbsolutePath();
    }

    /** 恢复 APK 内自带的内置 KO（覆盖可能残留的手动导入 / 仓库下载 KO）。 */
    public static void restoreBundledKo(Context c) throws IOException {
        File dir = c.getFilesDir();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建私有目录");
        File ko = new File(dir, KO);
        copyAsset(c, KO, ko);
        if (!ko.setReadable(true, false)) throw new IOException("kernelsu.ko chmod 失败");
    }

    /** 保存选定的 KO 文件，替换默认模块。 */
    public static void saveKo(Context c, byte[] data) throws IOException {
        File dir = c.getFilesDir();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建私有目录");
        File ko = new File(dir, KO);
        OutputStream out = new FileOutputStream(ko);
        try {
            out.write(data);
        } finally {
            out.close();
        }
        ko.setReadable(true, false);
    }

    /** 保存用户手动导入的 KO 文件，替换默认模块。 */
    public static void saveManualKo(Context c, InputStream in) throws IOException {
        File dir = c.getFilesDir();
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("无法创建私有目录");
        File ko = new File(dir, KO);
        copy(in, ko);
        ko.setReadable(true, false);
    }

    public static byte[] readKo(Context c) throws IOException {
        File ko = new File(c.getFilesDir(), KO);
        InputStream in = new java.io.FileInputStream(ko);
        try {
            return readAll(in, MAX_DOWNLOAD);
        } finally {
            in.close();
        }
    }

    private static void copyAsset(Context c, String name, File dst) throws IOException {
        InputStream in = c.getAssets().open(name);
        try {
            copy(in, dst);
        } finally {
            in.close();
        }
    }

    private static void copy(InputStream in, File dst) throws IOException {
        OutputStream out = new FileOutputStream(dst);
        try {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            out.close();
        }
    }

    // ---------- 内核版本与 vermagic 校验 ----------

    public static String unameCommand() {
        return "uname -r";
    }

    public static String idCommand() {
        return "id";
    }

    public static String moduleCheckCommand() {
        return "cat /proc/modules | grep -i kernelsu";
    }

    /** 检查 ksud 是否具备可执行权限（0755）。 */
    public static String ksudPermCommand(String ksudPath) {
        return "ls -l " + ksudPath + "; test -x " + ksudPath
                + " && echo KSUD_EXEC_OK || echo KSUD_NOT_EXEC";
    }

    public static String chmodKsudCommand(String ksudPath) {
        return "chmod 0755 " + ksudPath;
    }

    public static boolean ksudExecutable(String out) {
        return out != null && out.contains("KSUD_EXEC_OK");
    }

    /** 只认 id 输出里 uid 与 gid 同时为 0，uid=0/gid=1000 不算 root shell。 */
    public static boolean isRootShell(String idOut) {
        if (idOut == null) return false;
        boolean uid0 = false;
        boolean gid0 = false;
        for (String line : idOut.split("\n")) {
            String s = line.trim();
            if (s.contains("uid=0(") || s.contains("uid=0 ")) uid0 = true;
            if (s.contains("gid=0(") || s.contains("gid=0 ")) gid0 = true;
        }
        return uid0 && gid0;
    }

    /** cmd_skt 通道只保证 uid=0（gid 仍可能是 1000）；insmod 只需要 uid=0。 */
    public static boolean isRootUid(String idOut) {
        if (idOut == null) return false;
        for (String line : idOut.split("\n")) {
            String s = line.trim();
            if (s.contains("uid=0(") || s.contains("uid=0 ")) return true;
        }
        return false;
    }

    /** 从 uname -r 输出提取内核 release（首个空白前的 token）。 */
    public static String kernelVersion(String unameOut) {
        if (unameOut == null) return "";
        for (String line : unameOut.split("\n")) {
            String s = line.trim();
            if (s.isEmpty()) continue;
            int sp = firstSpace(s);
            return sp > 0 ? s.substring(0, sp) : s;
        }
        return "";
    }

    /**
     * 从 KO 二进制中提取 vermagic 所声明的内核 release。
     * 例：vermagic=4.14.193 SMP preempt mod_unload modversions aarch64 → 4.14.193
     */
    public static String vermagicKernel(byte[] ko) {
        if (ko == null) return "";
        byte[] needle = "vermagic=".getBytes(StandardCharsets.US_ASCII);
        for (int i = 0; i <= ko.length - needle.length; i++) {
            if (ko[i] != 'v') continue;
            boolean match = true;
            for (int k = 1; k < needle.length; k++) {
                if (ko[i + k] != needle[k]) {
                    match = false;
                    break;
                }
            }
            if (!match) continue;
            int s = i + needle.length;
            int e = s;
            while (e < ko.length && ko[e] > 0x20 && ko[e] < 0x7f) e++;
            String ver = new String(ko, s, e - s, StandardCharsets.US_ASCII);
            int sp = firstSpace(ver);
            return sp > 0 ? ver.substring(0, sp) : ver;
        }
        return "";
    }

    /** KO 的 vermagic 与设备内核版本严格一致才允许加载。 */
    public static boolean koMatches(String kernel, byte[] ko) {
        if (kernel == null || kernel.isEmpty()) return false;
        String ver = vermagicKernel(ko);
        return !ver.isEmpty() && kernel.equals(ver);
    }

    private static int firstSpace(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') return i;
        }
        return -1;
    }

    // ---------- 从 bbkroot 仓库检索匹配的 KO ----------

    /**
     * 在当前内核不是内置版本时，查询 bbkroot 仓库的 kernelsu/ 目录与最近 Releases，
     * 优先按文件名命中版本号，再按 vermagic 逐个校验，返回第一个匹配的 KO。
     */
    public static KoCandidate findInRepo(String kernel) throws IOException {
        if (kernel == null || kernel.isEmpty()) return null;
        List<String[]> entries = new ArrayList<String[]>();
        try {
            entries.addAll(parseKoEntries(new String(fetch(REPO_CONTENTS_API), StandardCharsets.UTF_8)));
        } catch (IOException ignored) {
            // 目录接口失败时仍继续尝试 Releases
        }
        try {
            entries.addAll(parseKoEntries(new String(fetch(REPO_RELEASES_API), StandardCharsets.UTF_8)));
        } catch (IOException ignored) {
            // Releases 失败时以目录结果为准
        }
        if (entries.isEmpty()) return null;

        // 同名去重；文件名包含当前内核版本的优先
        final String ver = kernel;
        Collections.sort(entries, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                boolean ha = a[0].contains(ver);
                boolean hb = b[0].contains(ver);
                return ha == hb ? 0 : (ha ? -1 : 1);
            }
        });
        String last = null;
        int tested = 0;
        for (String[] e : entries) {
            if (e[0].equals(last)) continue;
            last = e[0];
            if (tested++ >= MAX_CANDIDATES) break;
            byte[] data;
            try {
                data = fetch(e[1]);
            } catch (IOException ignored) {
                continue;
            }
            if (koMatches(kernel, data)) return new KoCandidate(e[0], e[1], data);
        }
        return null;
    }

    /** 轻量解析 GitHub JSON 中含 .ko 的 name + 下载链接条目。 */
    public static List<String[]> parseKoEntries(String json) {
        List<String[]> out = new ArrayList<String[]>();
        if (json == null) return out;
        int n = json.length();
        for (int i = 0; i < n; i++) {
            if (json.charAt(i) != '{') continue;
            int depth = 1;
            int j = i + 1;
            while (j < n && depth > 0) {
                char ch = json.charAt(j);
                if (ch == '{') depth++;
                else if (ch == '}') depth--;
                if (depth > 0) j++;
            }
            if (depth != 0) break;
            String obj = json.substring(i + 1, j);
            String name = jsonString(obj, "name");
            String url = jsonString(obj, "download_url");
            if (url == null) url = jsonString(obj, "browser_download_url");
            if (name != null && name.toLowerCase().endsWith(".ko") && url != null) {
                out.add(new String[]{name, url});
            }
        }
        return out;
    }

    private static String jsonString(String obj, String key) {
        String needle = "\"" + key + "\"";
        int p = obj.indexOf(needle);
        while (p >= 0) {
            int q = p + needle.length();
            while (q < obj.length() && Character.isWhitespace(obj.charAt(q))) q++;
            if (q < obj.length() && obj.charAt(q) == ':') {
                q++;
                while (q < obj.length() && Character.isWhitespace(obj.charAt(q))) q++;
                if (q < obj.length() && obj.charAt(q) == '"') {
                    StringBuilder sb = new StringBuilder();
                    for (int k = q + 1; k < obj.length(); k++) {
                        char c = obj.charAt(k);
                        if (c == '\\' && k + 1 < obj.length()) {
                            char next = obj.charAt(++k);
                            if (next == '/') sb.append('/');
                            else if (next == '"') sb.append('"');
                            else if (next == '\\') sb.append('\\');
                            else sb.append(next);
                        } else if (c == '"') {
                            return sb.toString();
                        } else {
                            sb.append(c);
                        }
                    }
                }
                return null;
            }
            p = obj.indexOf(needle, p + needle.length());
        }
        return null;
    }

    private static byte[] fetch(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "BBKOneRoot");
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new IOException("HTTP " + code);
            InputStream in = conn.getInputStream();
            try {
                return readAll(in, MAX_DOWNLOAD);
            } finally {
                in.close();
            }
        } finally {
            conn.disconnect();
        }
    }

    private static byte[] readAll(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (out.size() + n > limit) throw new IOException("文件超出大小上限");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    // ---------- 加载命令 ----------

    /** 直接用 /data/data/<pkg>/files 路径，不额外复制。 */
    public static String ksudPath(String filesDir) {
        return KSUD_PATH;
    }

    public static String koPath(String filesDir) {
        return KO_PATH;
    }

    /** 用 pm path 确认本应用包名已安装，路径即 /data/data/<pkg>/files。 */
    public static String pmPathCommand() {
        return "pm path " + PKG;
    }

    public static boolean pkgVisible(String pmOut) {
        return pmOut != null && pmOut.contains("package:") && pmOut.contains(PKG);
    }

    /** 检查私有目录里的 kernelsu.ko 是否可读。 */
    public static String koPermCommand(String koPath) {
        return "ls -l " + koPath + "; test -r " + koPath
                + " && echo KO_READ_OK || echo KO_NOT_READ";
    }

    public static boolean koReadable(String out) {
        return out != null && out.contains("KO_READ_OK");
    }

    /** 用户给的四行加载命令；ksud 与 KO 均直接位于应用私有目录，不复制到 /data/local/tmp。 */
    public static String[] attemptCommands(String ksudPath) {
        return attemptCommands(ksudPath, KO_PATH);
    }

    public static String[] attemptCommands(String ksudPath, String koPath) {
        return new String[]{
                "dmesg -c >/dev/null 2>&1",
                ksudPath + " insmod " + koPath + " allow_shell=1",
                "echo \"EXIT=$?\"",
                "cat /proc/modules | grep -i kernelsu"
        };
    }

    public static String dmesgCommand() {
        return "dmesg | grep -iE 'kernelsu|Crowning manager|allow_shell' | tail -n 12";
    }

    /** 只有 /proc/modules 中确实出现 kernelsu 才算加载成功。 */
    public static boolean loaded(String output) {
        if (output == null) return false;
        String s = output.toLowerCase();
        return s.contains("kernelsu") && !s.contains("no such file");
    }

    /** 从 pm path 输出中挑出第一个已安装的管理器包名。 */
    public static String findManager(String pmOutput) {
        if (pmOutput == null) return "";
        for (String pkg : MANAGERS) {
            if (pmOutput.contains("package:") && pmOutput.contains(pkg)) return pkg;
        }
        return "";
    }

    public static String managerProbeCommand(String pkg) {
        return "pm path " + pkg;
    }

    /** 拉起管理器：内核在 execve 时搜索 com.sukisu.nova 并自动加冕为 manager。 */
    public static String launchCommand(String pkg) {
        if ("com.sukisu.nova.ui".equals(pkg)) {
            return "am start -n com.sukisu.nova.ui/.MainActivity";
        }
        return "monkey -p " + pkg + " -c android.intent.category.LAUNCHER 1";
    }
}
