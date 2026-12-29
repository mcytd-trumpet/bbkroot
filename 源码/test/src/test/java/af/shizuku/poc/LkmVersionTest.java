package af.shizuku.poc;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import af.shizuku.poc.core.LkmRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 内核版本与 KO vermagic 校验，防止错配模块 insmod 引发内核恐慌。 */
public class LkmVersionTest {

    private static byte[] koWithVermagic(String v) {
        return ("\u007fELF" + "vermagic=" + v + " SMP preempt mod_unload modversions aarch64\u0000")
                .getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    public void kernelVersionTakesReleaseToken() {
        assertEquals("4.14.193", LkmRunner.kernelVersion("4.14.193\n"));
        assertEquals("4.14.193", LkmRunner.kernelVersion("4.14.193 #1 SMP PREEMPT Tue Dec 1 00:00:00 CST 2026 aarch64\n"));
        assertEquals("5.10.168-android12-9", LkmRunner.kernelVersion("  5.10.168-android12-9  \n"));
        assertEquals("", LkmRunner.kernelVersion(""));
        assertEquals("", LkmRunner.kernelVersion(null));
    }

    @Test
    public void vermagicExtractsKernelRelease() {
        assertEquals("4.14.193", LkmRunner.vermagicKernel(
                koWithVermagic("4.14.193")));
        assertEquals("5.10.168+", LkmRunner.vermagicKernel(
                koWithVermagic("5.10.168+")));
        assertEquals("", LkmRunner.vermagicKernel("no magic here".getBytes(StandardCharsets.US_ASCII)));
        assertEquals("", LkmRunner.vermagicKernel(null));
    }

    @Test
    public void koMatchesRequiresExactKernel() {
        byte[] ko = koWithVermagic("4.14.193");
        assertTrue(LkmRunner.koMatches("4.14.193", ko));
        assertFalse(LkmRunner.koMatches("4.14.190", ko));
        assertFalse(LkmRunner.koMatches("4.14.193+", ko));
        assertFalse(LkmRunner.koMatches("4.14.193-android12", ko));
        assertFalse(LkmRunner.koMatches("5.10.168", ko));
        assertFalse(LkmRunner.koMatches("", ko));
        assertFalse(LkmRunner.koMatches("4.14.193", "garbage".getBytes(StandardCharsets.US_ASCII)));
    }

    @Test
    public void bundledKoDeclaresExpectedKernel() throws Exception {
        File f = new File("../assets/kernelsu.ko");
        assertTrue("内置 KO 应存在", f.exists());
        byte[] data = Files.readAllBytes(f.toPath());
        assertEquals(LkmRunner.EXPECTED_KERNEL, LkmRunner.vermagicKernel(data));
        assertTrue(LkmRunner.koMatches(LkmRunner.EXPECTED_KERNEL, data));
    }

    @Test
    public void parseKoEntriesFromContentsAndReleases() {
        String contents = "[{\"name\":\"kernelsu\",\"path\":\"kernelsu\"},"
                + "{\"name\":\"kernelsu-4.14.193.ko\",\"download_url\":\"https://raw.example/kernelsu-4.14.193.ko\"},"
                + "{\"name\":\"ksud\",\"download_url\":\"https://raw.example/ksud\"}]";
        List<String[]> a = LkmRunner.parseKoEntries(contents);
        assertEquals(1, a.size());
        assertEquals("kernelsu-4.14.193.ko", a.get(0)[0]);
        assertEquals("https://raw.example/kernelsu-4.14.193.ko", a.get(0)[1]);

        String releases = "[{\"tag_name\":\"v3.1\",\"assets\":["
                + "{\"name\":\"BBKOneRoot-v3.1.apk\",\"browser_download_url\":\"https://example/app.apk\"},"
                + "{\"name\":\"kernelsu-5.10.168.ko\",\"browser_download_url\":\"https://example/k.ko\"}]}]";
        List<String[]> b = LkmRunner.parseKoEntries(releases);
        assertEquals(1, b.size());
        assertEquals("kernelsu-5.10.168.ko", b.get(0)[0]);
        assertEquals("https://example/k.ko", b.get(0)[1]);
    }

    @Test
    public void rootShellRequiresUidAndGidZero() {
        assertTrue(LkmRunner.isRootShell("uid=0(root) gid=0(root) groups=0(root)"));
        assertTrue(LkmRunner.isRootShell("term: uid=0 gid=0 root\nuid=0(root) gid=0(root)"));
        assertFalse(LkmRunner.isRootShell("uid=0(root) gid=1000(system) groups=1000(system)"));
        assertFalse(LkmRunner.isRootShell("uid=2000(shell) gid=2000(shell)"));
        assertFalse(LkmRunner.isRootShell(""));
        assertFalse(LkmRunner.isRootShell(null));
    }

    @Test
    public void ksudPermissionCheck() {
        String cmd = LkmRunner.ksudPermCommand("/data/data/com.hpplay.happycast/files/ksud");
        assertTrue(cmd.contains("test -x /data/data/com.hpplay.happycast/files/ksud"));
        assertTrue(LkmRunner.ksudExecutable("-rwxr-xr-x 1 root root 7308096 ksud\nKSUD_EXEC_OK"));
        assertFalse(LkmRunner.ksudExecutable("-rw-r--r-- 1 root root ksud\nKSUD_NOT_EXEC"));
        assertEquals("chmod 0755 /data/data/com.hpplay.happycast/files/ksud",
                LkmRunner.chmodKsudCommand("/data/data/com.hpplay.happycast/files/ksud"));
    }

    @Test
    public void repoCommandsAndLoaderCommandsStayIntact() {
        assertEquals("uname -r", LkmRunner.unameCommand());
        assertEquals("cat /proc/modules | grep -i kernelsu", LkmRunner.moduleCheckCommand());
        String[] cmds = LkmRunner.attemptCommands(LkmRunner.KSUD_PATH);
        assertEquals(4, cmds.length);
        assertEquals("dmesg -c >/dev/null 2>&1", cmds[0]);
        assertEquals("/data/data/com.hpplay.happycast/files/ksud insmod "
                + "/data/data/com.hpplay.happycast/files/kernelsu.ko allow_shell=1", cmds[1]);
        assertEquals("echo \"EXIT=$?\"", cmds[2]);
        assertEquals("cat /proc/modules | grep -i kernelsu", cmds[3]);
        assertTrue(LkmRunner.loaded("kernelsu 20480 0 - Live 0xffffffc0 (OE)"));
        assertFalse(LkmRunner.loaded("cat: /proc/modules: No such file or directory"));
    }

    @Test
    public void privateDirIsUsedDirectlyWithoutCopy() {
        assertEquals("pm path com.hpplay.happycast", LkmRunner.pmPathCommand());
        assertTrue(LkmRunner.pkgVisible("package:/data/app/~~x==/com.hpplay.happycast-1==/base.apk"));
        assertFalse(LkmRunner.pkgVisible("package:/data/app/~~x==/moe.shizuku.privileged.api-1==/base.apk"));
        assertEquals("/data/data/com.hpplay.happycast/files", LkmRunner.PRIVATE_DIR);
        assertEquals("/data/data/com.hpplay.happycast/files/ksud", LkmRunner.ksudPath("/data/user/0/com.hpplay.happycast/files"));
        assertEquals("/data/data/com.hpplay.happycast/files/kernelsu.ko",
                LkmRunner.koPath("/data/user/0/com.hpplay.happycast/files"));
        String cmd = LkmRunner.koPermCommand(LkmRunner.KO_PATH);
        assertTrue(cmd.contains("test -r /data/data/com.hpplay.happycast/files/kernelsu.ko"));
        assertTrue(LkmRunner.koReadable("-rw-r--r-- 1 root root 6119744 kernelsu.ko\nKO_READ_OK"));
        assertFalse(LkmRunner.koReadable("KO_NOT_READ"));
    }
}
