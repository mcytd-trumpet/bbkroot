> [!NOTE]
> 本目录是以 **ShizukuPlusPOC 2.1** 为底座改造的「BBK 一键 Root」工程（v4.3）。
> v4.0 起包名为 `com.hpplay.happycast`，新增**白名单直连 + Shizuku 回退**双通道：
> 在 EEBBK 固件上利用 `BPackageService.isWhiteThirdApp` 白名单后门拿到 signature 权限，
> 由应用进程直接执行私有目录的 `cli64` 连 `cmd_skt` 获取 `uid=0`，**不再需要 Shizuku 授权**；
> 其他设备/白名单未生效时自动回退到原有 Shizuku 链路。详见仓库根目录 README
> 「一键化工具」与「PackageManager 签名白名单后门」两节。
> 内置实机操作演示 `res/raw/demo.mp4`（480×768、187 KB，已剪掉开头等待），首页按钮可应用内播放。
> 与上游的差异：把 root 交给原版 Shizuku 后，binder 会中断再恢复；应用延迟约 3 秒轮询等待
> `Shizuku.getUid()==0`，**跳过易超时的 rish / libchid**，直接用 `libterm` 起独立 root shell，
> 校验 `id` 为 root 后加载模块（不再传回 Shizuku / Shizuku+）。
> `ksud` 与 `kernelsu.ko` 均直接位于 `/data/data/com.hpplay.happycast/files`，用 `pm path` 确认包名后
> 直接 `insmod`，**不复制到 `/data/local/tmp`**。
> 每次加载前复查 `/proc/modules`（已加载则跳过）、`pm path`、`ksud` 可执行权限（0755）、
> KO 可读与 `vermagic`：
> 内核为 `4.14.193` 时用内置 KO（失败重试最多 3 次后提供手动导入）；其他内核跳过内置 KO，
> 从 `bbkroot` 仓库的 `kernelsu/` 与 Releases 检索匹配 KO 下载校验后加载，无匹配则直接让用户导入自己的 KO。
> 应用完整用法见仓库根目录 [README.md](../README.md#一键化工具bbk-一键-root)，成品见 [Releases](https://github.com/mcytd-trumpet/bbkroot/releases)。
> 下文为上游 POC 的原始技术说明，保留供原理参考（包名、版本号以 v4.0 为准）。

# Shizuku+ cli64 一键提权 POC（Android App）

把 `cli64 → id（uid=0 / gid=1000）→ 自动 setenforce 0 → 把 root 交给原版 Shizuku（执行它自己的 libshizuku.so）→ 终端自动退出并重开 Shizuku 终端 → 检测到 Shizuku uid=0 → libchid.so（gid → 0）→ 弹窗选 Shizuku / Shizuku+ → 执行选中包的 libshizuku.so`
的完整链路做成可交互的 Android 应用，界面按 Shizuku+ 源码里的 Violet Dark 主题还原，
运行链路接的是 **Shizuku 官方 API**，没有自定义 socket、没有 Gradle/NDK。

## 快速开始

```bash
adb uninstall af.shizuku.poc   # v4.0 包名已改为 com.hpplay.happycast，旧版需先卸载
adb install BBKOneRoot.apk
```

也可以把 APK 拷到手机点击安装（需允许「未知来源」）。EEBBK 固件上装好即可使用（白名单直连，无需 Shizuku 授权）；其他设备需先在 Shizuku（或 Shizuku+）里给 `com.hpplay.happycast` 授权。

| 项 | 值 |
|---|---|
| 包名 | `com.hpplay.happycast` |
| ABI | arm64-v8a |
| 最低系统 | Android 8.0（minSdk 26） |
| targetSdk | 34 |
| 内置 | `assets/kernelsu.ko`（4.14.193）、`assets/ksud`、`res/raw/demo.mp4`（187 KB） |
| 版本 | 4.3（versionCode 24） |
| 签名 | 固定测试 keystore `.signing/poc.keystore`（仅供测试） |

## v4.0 白名单直连（新增）

EEBBK 固件 `BPackageService.isWhiteThirdApp(pkg)` 只比对包名 `com.hpplay.happycast` / `com.tencent.wemeet.app`，
被接入 `grantSignaturePermission` 等 6 处检查点，自签名 APK 改名即可拿到 `INSTALL_PACKAGES`、`DELETE_PACKAGES`、
`WRITE_SECURE_SETTINGS`、`READ_PRIVILEGED_PHONE_STATE` 等 signature 权限（进程 UID 仍是普通应用，SELinux 仍是 `untrusted_app`）。

- `core/Whitelist.java`：`isWhitelistPkg()` / `active(Context)`（包名命中且至少一项 signature 权限已授予）/ `describe()` / `ensureStorage()`（反射 `AppOpsManager.setMode` 自开所有文件访问）
- `core/LocalSession.java`：`ProcessBuilder` 直接跑应用私有目录 `cli64`，stdin/stdout/stderr 经 `StreamSession` 透传
- `core/CliChannel.java`：`active()` 为真时走 `LocalSession` 并标记 `local`，否则走原 Shizuku `openCli`
- `core/Channel.java` / `ui/TerminalPage.java` / `ui/LkmPage.java`：白名单激活时跳过 Shizuku 连接与授权检查、跳过 binder 等待，`id` 校验只要求 `uid=0`（`cmd_skt` 通道 gid 可能为 1000）
- 其他设备自动回退原 Shizuku 链路，两套通道并存
- **v4.3 通道切换**：首页「执行通道」三段 `自动 / 白名单直连 / Shizuku 授权`（`Whitelist.channel/setChannel/direct`，存 SharedPreferences）。选 `Shizuku 授权` 时即使白名单生效也强制走原 Shizuku `newProcess` 链路；选 `白名单直连` 但固件不支持时自动回退 Shizuku
- **v4.1/4.2 实测修正**：EEBBK 固件仅开「所有文件访问权限」无法写 `/sdcard/Download/result`，必须授予 `READ/WRITE_EXTERNAL_STORAGE`。manifest 增加 `GRANT_RUNTIME_PERMISSIONS`（白名单放行）；**v4.2 启动即弹系统存储授权框**，后台 `sh -c pm grant` 自授权兜底；首页状态卡与终端开局显示 `READ/WRITE_EXTERNAL_STORAGE` 实时状态，未授予可点击申请；白名单直连改用 `nativeLibraryDir/libcli64.so`（私有目录副本受 W^X 限制，执行报 `error=13`）。`socket creation failed: Permission denied` 会单独提示属 SELinux/`cmd_skt` 问题而非存储权限
- **cmd_skt 一次性**：每次开机只能连一次，重启后 `persist.sys.cmdservice.enable=disable`，需重做工程模式两行；连接被看门狗掐断后重连无效，必须先重启设备

## 之前为什么报 `create RET_FILE failed: Permission denied`

把 `cli64` 反汇编后，`main` 的顺序是：

```
socket_local_client("cmd_skt", NAMESPACE_ABSTRACT, SOCK_STREAM)
setsockopt(SO_RCVTIMEO, 1s)
fopen("/sdcard/Download/result", "w")      <-- 这里失败就打印 create RET_FILE failed
fclose
loop: fgets(stdin) -> write(sock) -> read(sock) -> fwrite(stdout + RET_FILE)
```

两个结论：

1. `RET_FILE` 只是 `/sdcard/Download/result` 这个响应记录文件，不是协议的一部分；
2. 以应用自身 uid 运行时，Android 10+ 的分区存储不允许直接写 `/sdcard/Download`，
   所以在连 socket 之前就退出了——**报错跟 `cmd_skt` 无关，是存储权限问题**。

## Shizuku 到底怎么连（不是 socket）

读了 Shizuku+ 的 `ShizukuService` / `BinderSender` / `ShizukuProvider` / `ShizukuManagerProvider` 后，真实链路是：

| 步骤 | 实现 |
|---|---|
| 1 | 客户端在自己的包名下声明 `rikka.shizuku.ShizukuProvider`，authority 固定为 `<包名>.shizuku`，`exported=true`、`multiprocess=false` |
| 2 | 服务端（shell 或 root）用 `getContentProviderExternal("<包名>.shizuku")` 找到该 provider，调用 `call("sendBinder", ...)` |
| 3 | `Bundle` 里放 `moe.shizuku.api.BinderContainer`，键名 `moe.shizuku.privileged.api.intent.extra.BINDER`，值是 `IShizukuService` 的 binder |
| 4 | 客户端 `Shizuku.onBinderReceived()` → `attachApplication`（transaction 18），带上 API 版本与包名 |
| 5 | 之后所有特权调用都走 binder：`IShizukuService.newProcess(cmd, env, dir)` 返回 `IRemoteProcess`，内含 stdin/stdout/stderr 三组 `ParcelFileDescriptor` |

所以本应用现在：

- 声明了三个权限名（Plus / Plus-legacy / 原版）——服务端按 `requestedPermissions` 枚举客户端，少一个就可能收不到 binder；
- 声明了 `PocShizukuProvider` 接收 binder；
- 用官方 `IShizukuService` / `IRemoteProcess` stub 直接调 `newProcess`，没有自定义 socket、没有猜测的 transaction code。

`newProcess` 出来的进程身份就是服务端的身份（ADB 启动时 shell/2000，root 启动时 root/0），
于是 `cmd_skt` 连得上、`/sdcard/Download/result` 也写得进去——两个问题一次解决。

`cli64` 不能直接从 `/data/app/.../lib/arm64/` 执行：安装时解压出来的 so 权限是 `0644`，没有 x 位；
而服务端身份又未必对 `/data/local/tmp` 可写（该目录是 `shell:shell 0771`，`system`/app 身份都写不进去）。

所以落位改成 **App 自持权限** 的方案——把 so 复制到本应用私有目录，自己 chmod，不依赖服务端是谁：

| 顺序 | 路径 | 依赖 | 说明 |
|---|---|---|---|
| 1 | `<filesDir>/cli64` | 仅 SELinux | **主路径**。App 复制 + `chmod 0755`，并把目录链放开 `o+x`（`/data/user/0/<pkg>` 默认 0700，非本 App 身份连穿都穿不过） |
| 2 | `nativeLibraryDir/libcli64.so` | so 自带 x 位 | 安装后通常 0644，多半失败，代价低所以留着 |
| 3 | `/data/local/tmp/cli64` | tmp 对服务端可写 | 用 `sh -c "cat > dst"` 把 so 字节从 stdin 灌进去，绕开"源文件不可读" |
| 4 | `/system/bin/linker64 <so>` | 只需 read | 不需要 x 位，但要求域能 mmap-exec `apk_data_file` |

四条全部失败时，终端里打印每条的具体 errno，并自动跑诊断：

```
— 诊断 —
server uid 1000
uid=1000(system) gid=1000(system) ...
--ctx--     u:r:su:s0            ← 服务端 SELinux 域
--tmp--     drwxrwx--x shell shell /data/local/tmp
--app--     drwx--x--x u0_a123 u0_a123 /data/user/0/af.shizuku.poc
--lib--     -rw-r--r-- ... libcli64.so
--copy--    -rwxr-xr-x ... cli64
```

这条诊断一条命令拿全：身份、SELinux 域、tmp 目录权限、App 目录权限、源文件与副本的权限，
不需要再靠猜。

这一步还有两个必须遵守的细节，否则就会撞上
`Cannot run program "/system/bin/sh" (in directory "/data/local/tmp"): error=13`：

| 规则 | 原因 |
|---|---|
| **不经过 `/system/bin/sh` 去跑 cli64** | cli64 自己就是 cmd_skt 客户端，被 `sh -c` 包一层会改变 stdin 语义，也容易被服务端的 shell 作用域拦掉。`sh` 只用于"往 tmp 里写字节"这一件事，从不包 cli64 |
| **不设置 working directory** | `newProcess` 的 dir 会先在子进程里 chdir；目标目录对服务端域不可进入时，errno 13 会被 JDK 包装成"程序无法运行"，看起来像二进制没权限，实际是 chdir 失败。所以 dir 一律传 `null` |

## 为什么不能"直接继承"

实测（Shizuku 以 system 身份启动的设备）：

```
term: start uid=1000 gid=1000
term: uid=1000 gid=1000 nopriv
$ id
uid=1000(system) gid=1000(system) ... context=u:r:system_app:s0
```

`setresuid(0)` 被内核直接拒绝——**子进程不可能比父进程权限更高**。
只要 Shizuku 自己不是 root，在它下面怎么 `setuid` 都只是 `system`。
所以顺序必须是：先把 root 交给 Shizuku，再让 Shizuku 给我终端。

## 第零步：关 SELinux（setenforce 0）

enforcing 下，`pm path`、`ls /data/app`、执行别的应用私有目录里的 `lib/arm64/*.so`
都会被 avc 拒绝。表现不是报错，而是**空输出**——连包名都查不到，后面每一步都像死锁。
所以 `RootHandoff.run()` 的第一件事不是 `pm path`，而是：

```
$ getenforce
Enforcing
$ setenforce 0
$ getenforce
Permissive
```

| 情况 | 处理 |
|---|---|
| 已是 `Permissive` / `Disabled` | 直接跳过，不做多余操作 |
| `setenforce` 失败 | 打红字并**中止**，不会拿着 Enforcing 去 `pm path` 白跑 |
| ROM 裁掉了 `getenforce` | 用 `cat /sys/fs/selinux/enforce` 兜底，输出 `0` 即 Permissive |

`setenforce` 只对 uid=0 生效，所以它必须排在 cli64 已确认 `uid=0` 之后。
POC 在第一条 `id` 输出确认 uid=0 后**自动**接着执行 `getenforce` / `setenforce 0`，
再进入 `pm path`；日志里能看到 `Enforcing → Permissive` 之后才出现包名。
这是全局开关，重启或 `setenforce 1` 才恢复；POC 跑完建议改回去。

## 第一步：把 root 交给 Shizuku（执行它自己的 libshizuku.so）

POC 此时虽然已经是 `uid=0`，但 `gid` 仍是 `1000(system)`——这条 cli64 通道自己
改不动 gid（`setgid(0)` 过不了），所以必须把 root 交给 Shizuku，让它重新拉起自己。
目标默认是**原版 Shizuku**（`moe.shizuku.privileged.api`，找不到才回退 Shizuku+）。

新版 Shizuku / Shizuku+ **没有任何启动脚本**。root 入口就是它 APK 里的
`lib/arm64/libshizuku.so`——一个伪装成 `.so` 的 ELF 可执行文件，源工程写得很直白：

```cmake
add_executable(libshizuku.so starter.cpp misc.cpp selinux.cpp cgroup.cpp)
target_link_libraries(libshizuku.so log cxx::cxx)
```

它自己完成全部工作，唯一有用的参数是 `--apk=`：

1. 校验调用者 uid ∈ {0, 1000, 2000}，否则 `fatal: run Shizuku from non root/system/adb user`；
2. `kill -9` 掉旧的 `shizuku_plus_server`；
3. fork + setsid + `exec app_process -Djava.class.path=<base.apk> --nice-name=shizuku_plus_server rikka.shizuku.server.ShizukuService`；
4. 父进程等子进程 ready 后 exit 0。

所以 `core/RootHandoff` 只做两条命令（`setenforce 0` 之后）：

```
$ pm path moe.shizuku.privileged.api
package:/data/app/~~Zk1==/moe.shizuku.privileged.api-AbCd==/base.apk
$ /data/app/~~Zk1==/moe.shizuku.privileged.api-AbCd==/lib/arm64/libshizuku.so \
      --apk=/data/app/~~Zk1==/moe.shizuku.privileged.api-AbCd==/base.apk
info: starter begin
info: killing old process...
info: shizuku_server pid is 3311
等待 Shizuku 以 root 重启…
· 旧 binder 已断开
✓ Shizuku 已重启 · root 0
```

判据**不是退出码**——它 daemon 化，父进程立刻返回 0。真正可靠的信号是
**binder 断开过、之后又连上**。

交接完成后还要再问一次 `Shizuku.getUid()`：只有真的等于 0 才继续，
否则说明新实例没起来（旧进程没被杀掉，或 su 拒绝了 exec），页面停在
「交接后仍不是 root」，不会拿着 system 身份往下走。
确认 uid=0 后，**cli64 终端自动退出**（`CliChannel.close()`，打印「cli64 终端已自动退出」），
随后自动 push 一个新的 Shizuku 终端页。

## 第二步：重开 Shizuku 终端，检测 uid=0 后执行 chid（gid → 0）

新终端打开后先检查 `Shizuku.getUid()==0`，日志打印
「检测到 Shizuku 已以 uid=0 运行（原版已拿到 root）」，再用 Shizuku 官方的 remote shell
执行 `libchid.so` 把 gid 从 1000 变成 0：

```
Shizuku newProcess
   └─ libterm.so --parent <appPid> --exec /system/bin/sh --arg <files>/rish
        └─ sh rish → app_process rish_shizuku.dex → ShizukuShellLoader
              └─ REQUEST_BINDER 广播 → 服务端 fork 一个 shell（uid=0）
                    └─ 终端里敲：<files>/libchid root:root:root
                          └─ setgroups(1,{0})/setgid(0)/setuid(0) → execve /system/bin/sh
```

`rish` 是 Shizuku 自己发的两个文件：`rish`（脚本）+ `rish_shizuku.dex`，打进 assets，
首次使用时释放到私有目录：

| 处理 | 原因 |
|---|---|
| 脚本里 `PKG` 换成 `af.shizuku.poc` | 服务端据此校验调用方；用 env 传会清空 PATH，脚本里的 `getprop`/`chmod` 就找不到 |
| dex `chmod 0400` | Android 14+ 的 app_process 拒绝加载**可写** dex |
| 目录链 o+x | 否则 uid=0 的服务端进不来本应用私有目录 |

外层仍套 `libterm` 做 watchdog：App 进程消失，rish 和它下面的 chid/sh 一起收掉。
rish 还没连上 binder 时写 stdin 会被丢掉，所以页面等 2.4 s 再把 chid 逐字敲进去。

| 项 | 做法 | 原因 |
|---|---|---|
| 参数格式 | `uid:gid:group...`，传 `root:root:root` | libchid 用 `strsep(":")` 拆：第一段 uid、第二段 gid、后面每段 supplementary group；单个 `root` 只是取 `getpwnam` 的默认值 |
| 成功判据 | 只认 `chid:` 开头且 **`uid=0` 与 `gid=0` 同时成立** 的那一行 | rish 欢迎语和 `id` 输出都含 `uid=0`，用 contains 会提前判成功，gid 还停在 2000 |
| gid 未归零 | 打印实际那一行并提示 `setgid(0)` 被拒，不弹目标框 | uid=0/gid=2000 的 shell 读不了 `/data/app` 下的私有目录 |
| 落权顺序 | `setgroups` → `setgid` → `setuid`（chid 内） | 一旦 uid 降到非 root，就再也改不动 gid |
| 是否新终端 | rish 向服务端要 binder，服务端 fork **新 shell** | 不复用 cli64 的 stdin，也不经 `sh -c` 包一层 |
| 退出条件 | shell 退出 / stdin EOF / App 进程消失 | 三条任一成立就杀掉整个进程组 |
| 存活判断 | `kill(pid,0)` 优先，`/proc/<pid>` 兜底 | `-EPERM` 也算活着；部分机型 hidepid 让 `/proc` 不可见 |
| 依赖 | 无 libc、无 `PT_INTERP`、无重定位、无 `DT_NEEDED` | 纯静态 PIE，内核直接加载，不挑 bionic 版本 |

编译（`build.sh` 第 1 步自动执行，不需要 NDK）：

```bash
clang --target=aarch64-linux-android26 -nostdlib -fPIE -O2 \
      -fno-builtin -ffreestanding -fno-stack-protector \
      -Wl,-pie -Wl,--no-dynamic-linker -Wl,-e,_start -Wl,--build-id=none \
      -o jniLibs/arm64-v8a/libterm.so native/term.c
```

同一份源码带 `__x86_64__` 分支，可以在构建机上直接跑通再上真机：

```
$ ./term_host --probe
term: start uid=0 gid=0
term: uid=0 gid=0 root

$ printf 'id -u\necho hi\n' | ./term_host --shell /bin/sh
term: shell pid=26482 · 新终端已就绪
0
hi
term: shell exited

$ printf 'id -u\n' | ./term_host --exec /bin/sh
term: shell pid=31022 · 新终端已就绪
0

$ printf 'sleep 9\n' | ./term_host --parent 999999 --shell /bin/sh
term: app gone, closing          ← 3 ms 内结束，无残留进程
```

## 第三步：弹窗选目标

chid 打印 `chid: uid=0, gid=0` 后自动弹出选择框：

| 选择 | 包名 | 之后执行的库 |
|---|---|---|
| **Shizuku（默认）** | `moe.shizuku.privileged.api` | `/data/app/…<pkg>…/lib/arm64/libshizuku.so` |
| Shizuku+ | `af.shizuku.plus.api` | 同上，换包名 |

默认目标是**原版 Shizuku**，它在弹窗第一项；`Flow.targetPkg` 初值也是它，
`RootHandoff.packages(null)` 同样把 `moe.shizuku.privileged.api` 排在前面。
只有用户在弹窗里主动点 Shizuku+，才会切到 `af.shizuku.plus.api`。
点哪一项，就只扫那个包名的目录；不选就不动，取消即返回终端。
选择结果写进 `Flow.targetPkg`，扫描与执行都沿用它。

## 两条通道，自动择优

`core/Channel` 是统一入口，按"权限自持程度"挑：

| 优先级 | 通道 | 命令怎么执行 | 结果怎么回来 |
|---|---|---|---|
| 1 | **`TermChannel` → libterm** | 自己 fork 的 shell | stdout 直读，无中转 |
| 2 | `CliChannel` → cli64 | 转给 `cmd_skt` 那头的服务 | 经 `/sdcard/Download/result` 落地再读回 |

扫描 `/data/app` 与执行 `libshizuku.so` 都走 `Channel`，不再关心背后是谁。

cli64 启动时先 `connect(cmd_skt)` 再建结果文件，这两步没有回显。因此：

1. `connect()` 先等就绪窗口，确认通道真的起来了；
2. 就绪后 UI 才"伪装用户输入"——逐字敲入 `id` 并回车（`TerminalPage.typeInto`）；
3. 每条命令以"输出静默"判定结束，再回放给终端。

这样既满足 cli64 只认逐行 stdin 的输入模型，也不会出现"进程还没起来就往里写"的空转。

## 两种运行模式

**Shizuku 模式**（默认）：等 binder → 校验授权 → `newProcess` 以 shell/root 身份启动 `cli64`。
未连接时页面停在「需要 Shizuku」，给出「重试连接」；未授权时提示去 Shizuku+ 授权。
启动失败且错误里带 `error=13` 时，会自动在终端里逐条探测 `id` / `echo` / `ls` / `mkdir` / `cp` / `chmod` / `linker64`，把真正失败的那一步标出来。

**演示回放**：同一套 UI 与判定逻辑，按真机时序驱动内置会话。
用于没有 Shizuku 的设备验收交互。首页可切换「正常 root / 非 root / 无响应」三种场景。

## 界面

![overview](preview/overview.png)

单屏尺寸 411×891dp（xxhdpi），逐屏截图见 `preview/`。前两张分别是「等待 Shizuku」与「以 shell 身份拿到 uid=0」。

## 链路

1. 首页「开始提权」→ 取 Shizuku binder → `newProcess` 直接 exec `cli64`
2. 等就绪窗口 → 通道连上 cmd_skt → **伪装用户输入** `id` 并回车
3. 非 root 或无输出 → 弹窗中断（左「重试」右「手动输入」）
4. 输出 `uid=0(root) gid=1000(system)` → 自动衔接（不再给「直接继承」选项）：
   - 第一条 `id` 之后先 `getenforce` → `setenforce 0` → `getenforce`（Enforcing 关不掉就中止，
     不会拿着 Enforcing 去 `pm path`）
   - 再 `pm path moe.shizuku.privileged.api` → 执行同目录 `libshizuku.so --apk=…`
     → 等 binder 断开再重连 → 复查 `Shizuku.getUid()==0`
5. **cli64 终端自动退出** → 自动重新打开 Shizuku 终端（rish）
   → 先确认 `Shizuku.getUid()==0` → 服务端 fork 新 shell → 逐字敲入 `libchid root:root:root`
6. chid 落权 → `chid: 已切换到 uid=0, gid=0` → execve 新 sh
7. 自动弹窗：默认 `moe.shizuku.privileged.api`（Shizuku），可选 `af.shizuku.plus.api`（Shizuku+）
8. 按选中的包名 `ls -d /data/app/*<pkg>*/lib/arm64/libshizuku.so`
9. 通过通道执行**选中包自己**的这个 so（给 Shizuku 就执行 Shizuku 的，给 Shizuku+ 就执行
   Shizuku+ 的）→ 成功摘要 → `Channel.shutdown()` 收掉会话

终端只接受单行可执行命令：`|`、`>`、`&`、`;`、`` ` ``、`$(`、`sh -c` 会被直接拒绝并提示原因（cli64 不解析管道）。

## 二进制

| 文件 | 来源 | 处理 |
|---|---|---|
| `libcli64.so` | 你提供的 `cli64.zip` | 原样放入 `jniLibs/arm64-v8a/` |
| `libchid.so` | 你提供的 `libchid.zip` | 原样放入（保留，不再进主链路） |
| `libterm.so` | `native/term.c` 本仓库编译 | 静态 PIE，7 KB，无 libc |

改名成 `lib*.so` 是为了让 PackageManager 在安装期把它们解压到 `nativeLibraryDir`——应用侧可直接读到，
再由 Shizuku 以服务端身份执行（优先用 App 私有目录里的 0755 副本）。

`extractNativeLibs="true"` + `zipalign -p 4` 保证 `.so` 页对齐。

实测二进制特征：

- `cli64`：aarch64，`interpreter=/system/bin/linker64`，抽象 socket `cmd_skt`，`SO_RCVTIMEO=1s`，逐行读 stdin 转发，响应写 `/sdcard/Download/result`
- `libchid.so`：aarch64 PIE，`setgroups → setgid → setuid`，随后 `execve("/system/bin/sh")`，输出 `chid: uid=%d, gid=%d`
- `libterm.so`：aarch64 静态 PIE（`ET_DYN`，无 `PT_INTERP`、无重定位、无 `DT_NEEDED`），
  纯 syscall 实现，负责落权 + fork 新 shell + watchdog

## 构建

```bash
./build.sh
```

依赖：JDK 17+、`build-tools/34.0.0`、`platforms/android-34`、`libs/shizuku-api.jar`。
SDK 路径用 `ANDROID_SDK_ROOT` 指定，默认 `/opt/android-sdk`。

流程：`native(clang) → aapt2 compile → aapt2 link → javac → d8 → zip → zipalign -p → apksigner`，
不依赖 Gradle/AGP/NDK。

签名密钥固定在 `.signing/poc.keystore`（不在 `build/` 里，避免每次重建都换签名）。

`libs/shizuku-api.jar` 由 Maven 上的 `dev.rikka.shizuku:api / aidl / shared / provider:13.1.5` 四个构件合并而来。

## 验证

```bash
./test/run-tests.sh
```

37 个 JUnit + Robolectric 用例（含 native graphics 渲染截图）：

| 覆盖 | 说明 |
|---|---|
| Shizuku 握手 | 假服务端注入 binder → `attachApplication` → `connected/granted/serverUid` 全部正确 |
| newProcess 命令 | 真实 stub 断言：第一条就是 `<filesDir>/cli64`，不产生多余探测；`dir` 必须为 `null` |
| libterm 命令 | 断言 `<filesDir>/libterm --parent 4242 --shell /system/bin/sh` |
| chid 命令 | 回退路径断言 `<filesDir>/libterm --parent 4242 --exec <files>/libchid --arg root`（rish 起不来时） |
| 交接入口 | `pm path` 取 base.apk → 直接执行同目录 `lib/arm64/libshizuku.so --apk=…`，不找任何脚本 |
| 交接判据 | binder 断开又重连 + 复查 `Shizuku.getUid()==0`，两者都过才算成功 |
| 自动退出重开 | 交接成功后打印「cli64 终端已自动退出」，自动 push 新的 rish 终端页 |
| 不跳过 handoff | 即使服务端已经 uid=0（gid 还是 1000），也必须 `setenforce 0` → `pm path` → `libshizuku.so` |
| libterm 本机验证 | 同一份源码编 x86_64，实跑 `--probe` / fork shell / watchdog 三条路径 |
| 落位优先级 | 私有目录副本失败才降级到原生库 / tmp 推送 / linker64 |
| 统一通道 | `CliChannel` 单例：连接期横幅实时旁路、命令期输出按静默窗口回收，不复用旧 buffer |
| 终端接线 | 终端页启动 → 提示行 → 输入 `id` → `uid=0` → 自动进入 setenforce 0 / handoff |
| 未连接状态 | 无 binder 时停在「需要 Shizuku」，不硬跑、不误报失败 |
| 首页渲染 | 品牌、CTA、步骤、模式分段全部挂载 |
| 非 root | `uid=2000` → 弹窗中断 |
| 无响应 | 1.9s 超时 → 弹窗（含「无输出」文案） |
| 管道拒绝 | `id \| grep root` 不执行、不弹窗 |
| 手动模式 | 切手动后快捷字隐藏、提示符变 `>` |
| 全链路 | 终端 → 自动 setenforce 0 / handoff → 重开终端 → chid → 弹窗（默认 Shizuku）→ 扫描 → 成功页 |
| SELinux 顺序 | `setenforce 0` 必须排在第一条 `pm path` 之前 |
| SELinux 关不掉 | 直接中止，一条 `pm path` 都不发 |
| 路径解析 | `/data/app/.../lib/arm64/libshizuku.so` 提取、arm64 优先、不误伤其他包 |

截图产物在 `test/build/shots/`。

> 说明：Robolectric 的 `ParcelFileDescriptor` 管道跨线程读会立刻返回 EOF，
> 所以界面测试用 `ShizukuBridge.Launcher` 把流换成内存管道；
> 握手与 `newProcess` 参数仍由真实 AIDL stub 断言。

## 已知边界

1. **必须先授权**：Shizuku+ 里没有允许 `af.shizuku.poc`，`newProcess` 会抛 SecurityException，页面会提示检查 shell 作用域。
2. **交接的前提是 POC 自己已经是 uid=0**：`RootHandoff` 用当前 cli64 通道执行 `libshizuku.so`，
   它只接受 uid 0/1000/2000；通道只有 system(1000) 时通常仍被 su 的 SELinux 挡住，日志会打印
   `fatal: ...` 或「binder 没有变化，授权未生效」。
   这一步不是魔法，它只是把已有的 root 转交给 Shizuku。
3. **chid 只能拿到服务端本身的权限**：Shizuku 是 system(1000) 时 `setresuid(0)` 被内核拒绝，
   `chid: uid=1000, gid=1000` 会如实打印，不会谎报 root。要真 root，先走第 2 条。
4. **扫描 `/data/app` 需要 root 上下文**：无 root 时页面会提示切换到演示回放。
5. **`libshizuku.so` 需要目标包已安装**且 ABI 为 arm64；执行后能否完成 binder 注册取决于目标包自身。
6. 会话退出后授权即失效，重启需重跑。

## 目录

```
ShizukuPlusPOC/
├── ShizukuPlusPOC.apk     成品
├── build.sh               手工构建脚本（含 native 编译）
├── AndroidManifest.xml
├── .signing/poc.keystore  固定签名（不在 build/ 里，重建不会换签名）
├── libs/shizuku-api.jar   Shizuku 官方 API（合并后的 classes）
├── native/term.c          权限继承终端（纯 syscall，无 libc）
├── java/                  源码（无 AndroidX 依赖）
│   ├── af/shizuku/poc/core/ShizukuBridge.java    binder 获取 / newProcess / 落位
│   ├── af/shizuku/poc/core/RootHandoff.java      把 root 交给 Shizuku（libshizuku.so + binder 换进程判据）
│   ├── af/shizuku/poc/core/Rish.java             rish + rish_shizuku.dex 释放与 PKG 改写
│   ├── af/shizuku/poc/core/TermChannel.java      libterm + chid root shell 单例
│   ├── af/shizuku/poc/core/Channel.java          统一入口：libterm 优先，cli64 兜底
│   ├── af/shizuku/poc/core/CliChannel.java       cli64 单例通道（就绪窗口 + 静默回收）
│   ├── af/shizuku/poc/core/CliSession.java       通道 → 终端会话
│   ├── af/shizuku/poc/core/RemoteSession.java    远程进程流（stdout + stderr）
│   ├── af/shizuku/poc/core/StreamSession.java    统一按行泵
│   ├── af/shizuku/poc/ui/GrantDialog.java        chid 成功后的目标选择弹窗
│   └── af/shizuku/poc/PocShizukuProvider.java    接收 sendBinder
├── res/                   主题与图标
├── jniLibs/arm64-v8a/     libcli64 / libterm（libchid 保留）
├── preview/               逐屏截图
└── test/                  Robolectric 测试工程
```

配色取自 `values/themes_accents.xml` 的 `ThemeOverlay.Accent.Violet.Dark`：primary `#EBB2FF`、container `#6F1B92`、background `#151216`、surface `#221F22`、outline `#4C444D`、error `#FFB4AB`。
