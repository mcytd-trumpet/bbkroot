package af.shizuku.poc.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 纯逻辑：命令合法性判定与 /data/app 路径解析，可在桌面 JVM 单测。 */
public final class Shell {

    public static final String PKG_PLUS = "af.shizuku.plus.api";
    public static final String PKG_ORIG = "moe.shizuku.privileged.api";

    private Shell() {}

    /**
     * cli64 的 cmd_skt 通道只接受单个可执行文件的参数行，
     * 不经过 shell，因此管道、重定向、命令串联都无意义。
     */
    public static String rejectReason(String raw) {
        if (raw == null) return "输入为空";
        String s = raw.trim();
        if (s.isEmpty()) return "输入为空";
        if (s.length() > 512) return "命令过长";
        if (s.contains("\n") || s.contains("\r")) return "只支持单行输入";
        String[] bad = {"|", "&", ";", ">", "<", "`", "$(", "${", "||", "&&"};
        for (String b : bad) {
            if (s.contains(b)) return "该通道不经过 shell，无法解析 " + b;
        }
        if (s.startsWith("sh ") || s.startsWith("bash ") || s.contains(" -c ")) {
            return "该通道不支持 sh -c 形式的复合命令";
        }
        return null;
    }

    public static boolean isAllowed(String s) {
        return rejectReason(s) == null;
    }

    /** 从 ls 结果中挑出目标包名对应的 libshizuku.so 绝对路径。 */
    public static String findLibPath(String stdout, String pkg) {
        if (stdout == null || pkg == null) return "";
        String q = Pattern.quote(pkg);
        Pattern p = Pattern.compile(
                "/data/app/[^\\s\"']*" + q + "[^\\s\"']*/lib/(?:arm64|arm64-v8a)/libshizuku\\.so");
        Matcher m = p.matcher(stdout);
        if (m.find()) return m.group();
        // 退化匹配：允许任意 ABI，仍以 arm64 优先
        Pattern p2 = Pattern.compile(
                "/data/app/[^\\s\"']*" + q + "[^\\s\"']*/lib/[^\\s\"']*/libshizuku\\.so");
        Matcher m2 = p2.matcher(stdout);
        return m2.find() ? m2.group() : "";
    }

    /** 真机上查 libshizuku.so 用的一行命令（由 cli64 通道原样下发）。 */
    public static String scanCommand(String pkg) {
        return "ls -d /data/app/*" + pkg + "*/lib/arm64/libshizuku.so";
    }

    public static boolean looksRoot(String output) {
        if (output == null) return false;
        String s = output.toLowerCase();
        return s.contains("uid=0") || s.contains("uid=0(root)");
    }

    public static String uidOf(String output) {
        if (output == null) return "";
        Matcher m = Pattern.compile("uid=\\d+\\(?[a-z0-9_-]*\\)?").matcher(output);
        return m.find() ? m.group() : "";
    }

    /** 从 id 输出里取 gid 片段，例如 {@code gid=1000(system)}。 */
    public static String gidOf(String output) {
        if (output == null) return "";
        Matcher m = Pattern.compile("gid=\\d+\\(?[a-z0-9_-]*\\)?").matcher(output);
        return m.find() ? m.group() : "";
    }

    /** chid 输出判定结果。 */
    public static final int CHID_NONE = 0;
    public static final int CHID_OK = 1;
    public static final int CHID_GID_BAD = 2;

    /**
     * 判断一行输出是不是 libchid 的落权结果。
     *
     * <p>只认 {@code chid:} 开头的那一行：rish 的欢迎语、{@code id} 的输出也都含
     * {@code uid=0}，用 contains 会让 chid 还没跑完就判定成功。
     * 成功必须同时满足 uid=0 与 gid=0——只改 uid 不改 gid 等于没落权。
     */
    public static int chidState(String line) {
        if (line == null) return CHID_NONE;
        String t = line.trim();
        if (!t.startsWith("chid:") || !t.contains("uid=")) return CHID_NONE;
        if (t.matches(".*\\buid=0\\b.*") && t.matches(".*\\bgid=0\\b.*")) return CHID_OK;
        return CHID_GID_BAD;
    }
}
