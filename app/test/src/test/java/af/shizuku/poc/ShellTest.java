package af.shizuku.poc;

import org.junit.Test;

import af.shizuku.poc.core.Shell;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ShellTest {

    @Test
    public void acceptsPlainSingleCommands() {
        assertNull(Shell.rejectReason("id"));
        assertNull(Shell.rejectReason("  whoami "));
        assertNull(Shell.rejectReason("./libchid.so root"));
        assertNull(Shell.rejectReason("ls -d /data/app"));
        assertTrue(Shell.isAllowed("getprop ro.product.cpu.abi"));
    }

    @Test
    public void rejectsShellMetaCharacters() {
        assertNotNull(Shell.rejectReason("id | grep root"));
        assertNotNull(Shell.rejectReason("id > /sdcard/x"));
        assertNotNull(Shell.rejectReason("id && whoami"));
        assertNotNull(Shell.rejectReason("echo `id`"));
        assertNotNull(Shell.rejectReason("echo $(id)"));
        assertNotNull(Shell.rejectReason("id;whoami"));
        assertNotNull(Shell.rejectReason("sh -c id"));
        assertNotNull(Shell.rejectReason(""));
        assertNotNull(Shell.rejectReason("   "));
        assertNotNull(Shell.rejectReason(null));
    }

    @Test
    public void parsesLibPathFromLs() {
        String out = "+ /data/app/~~79hdPiHcLdyKbZXtzL2I8A==/"
                + "af.shizuku.plus.api-mlCrgwuOTc-AyfH3X5l7cw==/lib/arm64/libshizuku.so";
        assertEquals("/data/app/~~79hdPiHcLdyKbZXtzL2I8A==/"
                        + "af.shizuku.plus.api-mlCrgwuOTc-AyfH3X5l7cw==/lib/arm64/libshizuku.so",
                Shell.findLibPath(out, Shell.PKG_PLUS));
        assertEquals("", Shell.findLibPath(out, Shell.PKG_ORIG));
        assertEquals("", Shell.findLibPath("", Shell.PKG_PLUS));
        assertEquals("", Shell.findLibPath(null, Shell.PKG_PLUS));
    }

    @Test
    public void prefersArm64WhenMultipleAbis() {
        String out = "/data/app/x/af.shizuku.plus.api-1/lib/arm64/libshizuku.so\n"
                + "/data/app/x/af.shizuku.plus.api-1/lib/arm/libshizuku.so";
        assertTrue(Shell.findLibPath(out, Shell.PKG_PLUS).contains("/arm64/"));
    }

    @Test
    public void doesNotMatchLookalikePackage() {
        String out = "/data/app/x/af.shizuku.plus.api.clone-1/lib/arm64/libshizuku.so";
        // 子串匹配是设计内行为（目录名带后缀时仍能命中），但不能误伤完全无关的包
        assertEquals("", Shell.findLibPath(out, Shell.PKG_ORIG));
    }

    @Test
    public void buildsScanCommand() {
        assertEquals("ls -d /data/app/*af.shizuku.plus.api*/lib/arm64/libshizuku.so",
                Shell.scanCommand(Shell.PKG_PLUS));
    }

    @Test
    public void detectsRootOutput() {
        assertTrue(Shell.looksRoot("uid=0(root) gid=0(root) groups=0(root)"));
        assertFalse(Shell.looksRoot("uid=2000(shell) gid=2000(shell)"));
        assertFalse(Shell.looksRoot(""));
        assertEquals("uid=0(root)", Shell.uidOf("uid=0(root) gid=0(root)"));
    }

    @Test
    public void chidNeedsBothUidAndGidZero() {
        // 真正的 chid 输出
        assertEquals(Shell.CHID_OK, Shell.chidState("chid: 已切换到 uid=0, gid=0"));
        // uid 到了、gid 没到：不能当成成功
        assertEquals(Shell.CHID_GID_BAD, Shell.chidState("chid: 已切换到 uid=0, gid=2000"));
        assertEquals(Shell.CHID_GID_BAD, Shell.chidState("chid: 已切换到 uid=1000, gid=1000"));
        // 不是 chid 的行一律忽略（rish 欢迎语、id 输出都会含 uid=0）
        assertEquals(Shell.CHID_NONE, Shell.chidState("uid=0(root) gid=0(root) groups=0(root)"));
        assertEquals(Shell.CHID_NONE, Shell.chidState("→ 在 Shizuku 终端里执行："));
        assertEquals(Shell.CHID_NONE, Shell.chidState(null));
    }
}
