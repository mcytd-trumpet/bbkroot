package af.shizuku.poc;

import rikka.shizuku.ShizukuProvider;

/**
 * Shizuku 客户端接收端。
 *
 * <p>服务端会用 {@code getContentProviderExternal("<包名>.shizuku")} 找到这个 provider，
 * 再调用 {@code call("sendBinder", ...)} 把 IShizukuService 的 binder 交过来。
 * 因此它必须 exported、multiprocess=false，且 authority 固定为 {@code 包名.shizuku}。
 *
 * <p>关掉 Sui 自动初始化：Sui 是另一套 root 方案，这里只需要 Shizuku。
 */
public class PocShizukuProvider extends ShizukuProvider {

    @Override
    public boolean onCreate() {
        disableAutomaticSuiInitialization();
        return super.onCreate();
    }
}
