package af.shizuku.poc.core;

/** 一次运行期间的共享状态。 */
public final class Flow {

    public static final int STEP_IDLE = 0;
    public static final int STEP_SESSION = 1;
    public static final int STEP_ROOT = 2;
    public static final int STEP_INHERIT = 3;
    public static final int STEP_CHID = 4;
    public static final int STEP_GRANT = 5;
    public static final int STEP_DONE = 6;
    public static final int STEP_LKM = 7;

    public static int step = STEP_IDLE;
    /** 默认交给原版 Shizuku；Shizuku+ 只在用户主动选时使用。 */
    public static String targetPkg = Shell.PKG_ORIG;
    public static String libPath = "";
    public static String uidLine = "";
    public static boolean demo = false;
    public static String demoCase = "root";   // root | nonroot | silent
    /** 一键化下半部分：KernelSU LKM 与 SukiSU 管理器状态。 */
    public static boolean lkmLoaded = false;
    public static String managerPkg = "";
    public static String moduleLine = "";

    private Flow() {}

    public static void reset() {
        step = STEP_IDLE;
        targetPkg = Shell.PKG_ORIG;
        libPath = "";
        uidLine = "";
        lkmLoaded = false;
        managerPkg = "";
        moduleLine = "";
    }

    public static String targetLabel() {
        return Shell.PKG_PLUS.equals(targetPkg) ? "Shizuku+" : "Shizuku";
    }
}
