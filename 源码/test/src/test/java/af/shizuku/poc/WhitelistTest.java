package af.shizuku.poc;

import android.content.Context;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import af.shizuku.poc.core.LkmRunner;
import af.shizuku.poc.core.Whitelist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(manifest = "../AndroidManifest.xml", sdk = 33)
public class WhitelistTest {

    @After
    public void tearDown() {
        Whitelist.forced = null;
        Whitelist.setChannel(RuntimeEnvironment.getApplication(), Whitelist.CHANNEL_AUTO);
    }

    @Test
    public void whitelistPackagesMatchFirmwareCheck() {
        assertTrue(Whitelist.isWhitelistPkg("com.hpplay.happycast"));
        assertTrue(Whitelist.isWhitelistPkg("com.tencent.wemeet.app"));
        assertFalse(Whitelist.isWhitelistPkg("af.shizuku.poc"));
        assertFalse(Whitelist.isWhitelistPkg("org.robolectric.default"));
        assertFalse(Whitelist.isWhitelistPkg(null));
        assertEquals(4, Whitelist.SIGNATURE_PERMS.length);
        assertEquals("com.hpplay.happycast", Whitelist.PKG);
        assertEquals("com.hpplay.happycast", LkmRunner.PKG);
        assertEquals("/data/data/com.hpplay.happycast/files", LkmRunner.PRIVATE_DIR);
    }

    @Test
    public void forcedSwitchDrivesDescribeAndActive() {
        Context c = RuntimeEnvironment.getApplication();
        Whitelist.forced = true;
        assertTrue(Whitelist.active(c));
        assertTrue(Whitelist.describe(c).contains("白名单直连"));
        Whitelist.forced = false;
        assertFalse(Whitelist.active(c));
        assertTrue(Whitelist.describe(c).contains("未激活"));
    }

    @Test
    public void channelSwitchKeepsShizukuFallbackAvailable() {
        Context c = RuntimeEnvironment.getApplication();
        Whitelist.forced = true;
        Whitelist.setChannel(c, Whitelist.CHANNEL_AUTO);
        assertTrue(Whitelist.direct(c));

        Whitelist.setChannel(c, Whitelist.CHANNEL_DIRECT);
        assertTrue(Whitelist.direct(c));

        // 即便白名单生效，手动选 Shizuku 也必须走原 Shizuku 通道
        Whitelist.setChannel(c, Whitelist.CHANNEL_SHIZUKU);
        assertTrue(Whitelist.active(c));
        assertFalse(Whitelist.direct(c));
        assertEquals("Shizuku 授权", Whitelist.channelLabel(c));

        // 白名单不生效时即使选了直连也回退
        Whitelist.forced = false;
        Whitelist.setChannel(c, Whitelist.CHANNEL_DIRECT);
        assertFalse(Whitelist.direct(c));
    }

    @Test
    public void rootUidRelaxedCheck() {
        assertTrue(LkmRunner.isRootUid("uid=0(root) gid=1000(system) groups=1000(system)"));
        assertFalse(LkmRunner.isRootUid("uid=1000(system) gid=1000(system)"));
        assertFalse(LkmRunner.isRootUid(null));
        assertFalse(LkmRunner.isRootShell("uid=0(root) gid=1000(system)"));
        assertTrue(LkmRunner.isRootShell("uid=0(root) gid=0(root) groups=0(root)"));
    }
}
