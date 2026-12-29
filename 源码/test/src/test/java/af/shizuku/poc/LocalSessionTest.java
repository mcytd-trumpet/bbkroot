package af.shizuku.poc;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.List;

import af.shizuku.poc.core.LocalSession;
import af.shizuku.poc.core.Session;

import static org.junit.Assert.assertTrue;

/** 白名单直连用的本地进程会话：用 /bin/cat 验证 stdin → stdout 回显链路。 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class LocalSessionTest {

    @Test
    public void localProcessStartsAndEchoesStdin() throws Exception {
        LocalSession s = new LocalSession("/bin/cat");
        final List<String> lines = new ArrayList<String>();
        s.start(new Session.Listener() {
            @Override
            public void onLine(String text, int kind) {
                lines.add(text);
            }

            @Override
            public void onExit(int code) {
            }

            @Override
            public void onFail(String reason) {
                lines.add("FAIL:" + reason);
            }
        });
        Thread.sleep(300);
        s.send("bbk-hello");
        for (int i = 0; i < 40 && !lines.toString().contains("bbk-hello"); i++) {
            ShadowLooper.idleMainLooper();
            Thread.sleep(50);
        }
        assertTrue("应收到本地进程回显：" + lines, lines.toString().contains("bbk-hello"));
        s.close();
    }
}
