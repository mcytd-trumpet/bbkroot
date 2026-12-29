<div align="center">

<img src="assets/cover.jpg" width="600" alt="视频封面：步步高临时 root 教程">

<h1>步步高 · 临时 root</h1>

<h3>不刷 boot、不动分区的「借道式」root</h3>

<p>借紫光展锐工程模式拿到一个高权限 shell，用它把 Shizuku 以 root 身份拉起来，再通过 ShizukuPlus 的 SU 桥接，把 <code>uid=0</code> 借给普通 App。重启即失效 —— 所以叫「临时」。</p>

<p>进阶篇进一步借这条 shell 用 <code>ksud</code> 动态 <code>insmod</code> 内核模块，把 <b>KernelSU LKM</b> 也拉起来，从而拿到内核态 root 与模块体系。本仓库已附 <code>kernelsu/</code> 下的 <code>kernelsu.ko</code> 与 <code>ksud</code>。</p>

<p>
<kbd>Android 8.1+</kbd>&nbsp;
<kbd>arm64-v8a</kbd>&nbsp;
<kbd>UNISOC / 紫光展锐</kbd>&nbsp;
<kbd>ShizukuPlus</kbd>&nbsp;
<kbd>KernelSU LKM</kbd>
</p>

<p>
<a href="#三十秒读懂">读懂</a> ·
<a href="#原理">原理</a> ·
<a href="#完整步骤">步骤</a> ·
<a href="#kernelsu-lkm-加载进阶">进阶</a> ·
<a href="#速查表">命令</a> ·
<a href="#横向对比">对比</a> ·
<a href="#风险清单">风险</a> ·
<a href="#适配判断">适配</a> ·
<a href="#常见问题">FAQ</a>
</p>

</div>

> [!WARNING]
> 这是一条**调试用途**的临时 root 路径。它会把 SELinux 降为 Permissive、打开厂商调试后门（`cmdservice`），期间任何拿到 `su` 的程序都能读取应用私有目录。请只在**备用机、已备份**的设备上尝试，用完立即重启。

---

## 三十秒读懂

| 你在问什么 | 答案 |
| :--- | :--- |
| 这是真 root 吗 | 不是。拿到的是**用户态** `uid=0`，借的是 Shizuku 的壳，不是内核态 root |
| 改了什么 | 只改运行时属性 + SELinux 状态，**不写 boot / init_boot**，不动分区 |
| 能撑多久 | 重启即失效，设备回到未 root 状态 |
| 要解 BL 吗 | 不需要 |
| 门槛在哪 | 固件里还留着「紫光展锐工程模式」的 `Adb shell`，且 `setprop` 可写 |
| 谁适合看 | 不想解 BL / 刷 boot，又想在步步高上体验 KernelSU LKM 的折腾党 |

**视频信息**

| 项目 | 基础篇（文档主体） | 进阶篇（KernelSU LKM） |
| :--- | :--- | :--- |
| 标题 | 步步高临时 root 教程（这回是真的） | ，（BV1tVUfzEEwj） |
| 作者 | 抖音 @没有灵感的兔子 | B 站 @没有灵感的兔子 |
| 时长 / 画质 | 1:42 · 922×576 | 1:01 · 480×768 |
| 发布 | 2026-11-29 11:10 | 2026-12-21 18:31 |
| 解析方式 | 0.5 fps 抽取 51 帧后逐帧读画面文字，非语音转写 | 按 1–2 s 间隔抽帧逐帧读画面文字与字幕，非语音转写 |

---

## 原理

<p align="center">
<code>工程模式</code> → <code>cmdservice</code> → <code>Shizuku (root)</code> → <code>su</code> → <code>普通 App</code>
</p>

视频里的操作顺序看着跳跃，实际上是一条**单向的权限传递链**：后一环完全依赖前一环拿到的权限，缺一个就断。

- **01 · 入口 —— 紫光展锐工程模式**。用「Activity启动器」直接拉起系统隐藏的工程模式。桌面没有图标，只能靠 Activity 名跳转；这一步打不开，后面全部作废。
- **02 · 通道 —— cmdservice**。在该页的 `Adb shell` 里跑 CLI 客户端 + 打开 `persist.sys.cmdservice.enable`。厂商遗留的调试服务，命令以远高于普通 App 的身份执行。
- **03 · 载体 —— Shizuku（root 模式）**。借这条 shell 启动 Shizuku，状态页显示「正在运行 · root」。Shizuku 本身只是权限中介，是这条 shell 让它以 root 身份运行。
- **04 · 出口 —— SU 桥接**。关 SELinux，把 uid / gid 切成 0，再让 ShizukuPlus 认这个 `su`。普通 App 调 `su` 时被转发到这个桥接服务，看起来就是 root。

> [!NOTE]
> 视频在第 4 步之后**停掉了原版 Shizuku，改用 ShizukuPlus**。原因是两者会抢同一个授权通道：原版负责「把服务以 root 跑起来」，Plus 负责「把 su 借出去」，不同时运行。

**进阶篇的链路**在原链路上再接一环，把用户态 `uid=0` 升级成内核态 root：

<p align="center">
<code>工程模式 / cmd_skt</code> → <code>uid=0 · gid=0</code> → <code>ksud insmod kernelsu.ko allow_shell=1</code> → <code>KernelSU 管理器</code> → <code>Sukisu / 模块</code>
</p>

`cmd_skt` 直接给出的是 `uid=0(root) gid=1000(system)`，所以视频里先用 `chid` 把 gid 归零，再执行 `insmod`。这一步需要一份**与本设备内核匹配**的 `kernelsu.ko`；本仓库 `kernelsu/` 下附的就是视频作者使用的 arm64 文件，不保证跨机型通用。

---

## 完整步骤

102 秒拆成 10 个可复现的动作。**点击任意一行**展开该步的截图、命令与判据。

<details>
<summary><b>01 · 起点</b> &nbsp;<code>00:00</code>&nbsp; 一台普通状态的平板</summary>

<br>

<img src="assets/step-01-home.jpg" width="800" alt="步步高平板桌面，可见作业工具、语文、英语、数学、精品视频、阅读与 Shizuku+">

- 桌面能看到作业工具、语文 / 英语 / 数学、精品视频、阅读，以及**已经装好的 Shizuku+**。
- 字幕：「带来高一级的步步高临时 root 的教程」——「高一级」是相对此前那些已失效的教程说的。

**前置**：已装 Shizuku+，能进系统设置，有一台能上网的设备（下载资源包）。

</details>

<details>
<summary><b>02 · 取资源</b> &nbsp;<code>00:02</code>&nbsp; 用内置浏览器下载作者的资源包</summary>

<br>

<img src="assets/step-02-browser.jpg" width="800" alt="内置浏览器下载页，居中提示正在加载资源文件、首次加载会比较慢">

- 用平板自带浏览器打开作者的资源页，画面提示「**正在加载资源文件…** 首次加载会比较慢」，等它下载完。
- 入口在浏览器右上角菜单：内置浏览器 / 极速下载器 / 高级设置 / 更新管理。
- 作者同时打了一句关键提示：**教程并不适用全部最新机型**。

**产物**：一个名为 `123` 的文件夹，后面所有命令都在里面执行。

</details>

<details>
<summary><b>03 · 找入口</b> &nbsp;<code>00:12</code>&nbsp; Activity启动器 → 紫光展锐工程模式</summary>

<br>

<img src="assets/step-03-activity.jpg" width="800" alt="Activity 启动器列表，其中可见紫光展锐工程模式">

- 桌面没有工程模式图标，所以用一个「Activity启动器」直接跳 Activity。
- 列表里能点到：设置建议、关于手机、系统、原生文件管理、**紫光展锐工程模式**、无障碍、开发者选项。

**判据**：列表里没有这一项，说明固件已经把它裁掉了，后面不用试了。

</details>

<details open>
<summary><b>04 · 开洞</b> &nbsp;<code>00:24</code>&nbsp; 工程模式 Adb shell 里的两行命令</summary>

<br>

<img src="assets/step-04-adbshell.jpg" width="800" alt="工程模式 Adb shell 界面，上方输入框已填入 libcli-pie.so 路径，右侧为开始按钮">

界面叫 **Adb shell**，两个输入框、各配一个「开始」按钮：

```bash
# 第 1 行：启动 CLI 客户端，连本机 cmdservice
/data/app/~~…==/com.mcporter.app-…==/lib/arm64/libcli-pie.so

# 第 2 行：打开 cmdservice 开关
setprop persist.sys.cmdservice.enable enable
```

> [!IMPORTANT]
> 路径中间那段 base64（`~~…==`）**每台机器、每次安装都不同**，必须换成自己设备上的真实路径。可以先用 `pm path com.mcporter.app` 或文件管理器查。

属性值在画面里被键盘挡住一部分，按可见片段还原为 `enable`；若你的固件不认，再试 `1` 或 `true`。

</details>

<details open>
<summary><b>05 · 连上</b> &nbsp;<code>00:26</code>&nbsp; 两个「开始」同时点，直到出现 Connected</summary>

<br>

<img src="assets/step-05-connected.jpg" width="800" alt="Adb shell 结果区出现 Connected to the server. 与 Enter command 提示">

- 字幕：「两个同时点，直到出现连接成功就是成功了」。
- 结果区出现：

```text
Connected to the server.
Enter command (type 'exit' to quit):
```

这说明拿到的是一个**可交互**的高权限 shell，而不是一次性执行。

**判据**：没有 `Connected` 这行，就是路径错、属性没写进去，或者服务被裁了。

</details>

<details>
<summary><b>06 · 铺现场</b> &nbsp;<code>00:30</code>&nbsp; 把终端脚本放进同一个文件夹</summary>

<br>

<img src="assets/step-06-files.jpg" width="800" alt="文件管理器中的 123 文件夹，内含 rish、rish_shizuku.dex、su 等文件">

在 `/storage/emulated/0/123` 里备好：

- `rish`、`rish_shizuku.dex` —— Shizuku 的终端脚本
- `su` —— 后面要被「自定义 su 命令」指向的那个文件

字幕：「去 Shizuku 中点击『在终端中使用 Shizuku』，我是保存在了这个文件夹」。

**原因**：后面所有命令都在这个目录执行，`./su` 才能被找到。

</details>

<details>
<summary><b>07 · 松绑</b> &nbsp;<code>00:38</code>&nbsp; 关掉 SELinux：<code>setenforce 0</code></summary>

<br>

<img src="assets/step-07-setenforce.jpg" width="800" alt="终端中执行 setenforce 0 并返回结果，Shizuku 显示已授权的应用记录">

在连上 server 的终端里执行：

```bash
setenforce 0
```

- 把 SELinux 从 Enforcing 降到 Permissive，否则后面跨域访问 `/data` 会被拦。
- 紧接着把权限「继承」给 Shizuku，Shizuku 里能看到已授权应用的记录 —— 字幕称为「权限给成功了」。

**风险**：全局降级 SELinux，等于把系统最后一道门也打开，只应在调试时短暂使用。

</details>

<details>
<summary><b>08 · 换壳</b> &nbsp;<code>00:48</code>&nbsp; 停掉原版 Shizuku，改用 ShizukuPlus</summary>

<br>

<img src="assets/step-08-shizuku.jpg" width="800" alt="Shizuku 状态页显示正在运行、版本 13.6.0、已授权 3 个应用">

- 字幕：「我们需要用的是 ShizukuPlus 的 SU 桥接功能，需要卸载 Shizuku」，随后「停止 Shizuku 以免两个服务打架」。
- 画面里 Shizuku 状态页：**正在运行 · 版本 13.6.0**，已授权 3 个应用；字幕接过一句「看到权限给成功了」。

**分工**：原版负责「把服务以 root 跑起来」，Plus 负责「把 su 借出去」，不同时运行。

</details>

<details>
<summary><b>09 · 落地</b> &nbsp;<code>01:00</code>&nbsp; <code>./su</code> → uid=0、gid=0 → whoami = root</summary>

<br>

<img src="assets/step-09-whoami.jpg" width="800" alt="终端提示符已变为 root，下方展开的常用命令抽屉里可见 setenforce 0">

```bash
cd /storage/emulated/0/123
./su
whoami
```

- `su` 后终端提示「已切换到 uid=0, gid=0」。
- `whoami` 直接输出 `root`；提示符变成 `root@…#`，画面下方「常用」抽屉里还能看到刚执行过的 `setenforce 0`。

**验收三个信号**：uid / gid 为 0、`whoami` 为 root、第三方文件管理器能进 `/data`。

</details>

<details>
<summary><b>10 · 出口</b> &nbsp;<code>01:12</code>&nbsp; Shizuku+ 里把「自定义 su 命令」指过去</summary>

<br>

<img src="assets/step-10-subsuit.jpg" width="800" alt="ShizukuPlus 设置中自定义 su 命令填写 /data/local/tmp/su">

- 设置 → 启动 → **自定义 su 命令**：填 `/data/local/tmp/su`。
- 之后 MT 管理器等 App 申请 root，就走这个 `su`，实际是向 Shizuku+ 的桥接服务要权限。
- 视频结尾用 MT 管理器浏览 `/data` 验证，并总结「关闭 SELinux 和临时 root 功能也是非常强大」。

**注意**：这里的路径和第 6 步的 `123` 文件夹不一致 —— 说明 `su` 最后被复制到了 `/data/local/tmp/`。照做时两条路径必须指向**同一个真实存在的文件**。

</details>

---

## KernelSU LKM 加载（进阶）

进阶篇（B 站 BV1tVUfzEEwj，61 秒）不再满足于用户态 `uid=0`：它借同一条 `cmd_skt` 高权限 shell，用 `ksud` 把 `kernelsu.ko` 动态加载进内核，让设备获得**内核态 root**。本仓库已将这两个 arm64 文件放在 `kernelsu/` 下。

| 文件 | 类型 | 设备端目标路径 | 作用 |
| :--- | :--- | :--- | :--- |
| `kernelsu/ksud` | ELF 64-bit PIE，ARM aarch64 | `/data/local/tmp/ksud` | KernelSU 用户态守护 / 加载器，负责 `insmod` |
| `kernelsu/kernelsu.ko` | ELF 64-bit relocatable，ARM aarch64 | `/data/local/tmp/kernelsu.ko` | KernelSU 内核模块（LKM） |

> [!IMPORTANT]
> 内核模块与**具体内核版本、符号表**强绑定。`kernelsu.ko` 只在视频所用机型 / 内核上验证过，换设备请先确认内核匹配；`insmod` 失败时以 `dmesg` 输出为准。

<details>
<summary><b>A · 准备 root shell</b> &nbsp; 视频 00:00–00:30 &nbsp; 工程模式 → Shizuku+ 一键接管 <code>cmd_skt</code></summary>

<br>

- 前半段与基础篇一致：工程模式 `Adb shell` 填入 `libcli-pie.so` 真实路径与 `setprop persist.sys.cmdservice.enable enable`，出现 `Connected to the server.`。
- 视频紧接着用 Shizuku+ 的「**一键接管 cmd_skt**」取得高权限交互 shell，`cli64` 中依次可见：

```text
$ id
uid=1000(system) gid=1000(system) context=u:r:mg_services:s0
cmd_skt connected 1/1
Server response:
uid=0(root) gid=1000(system) context=u:r:cmd_services:s0
```

- 此时 **uid 已是 0，但 gid 仍是 1000**。视频随后用 `chid`（`libchid.so`）把 gid 归零，字幕「准备工作做完了，可以加载内核了」。

</details>

<details open>
<summary><b>B · 加载内核</b> &nbsp; 视频 00:32–00:44 &nbsp; <code>ksud insmod kernelsu.ko allow_shell=1</code></summary>

<br>

把仓库 `kernelsu/` 内的两个文件传到 `/data/local/tmp/`，在已取得 `uid=0 / gid=0` 的终端里执行（命令按画面转录）：

```bash
dmesg -c >/dev/null 2>&1
/data/local/tmp/ksud insmod /data/local/tmp/kernelsu.ko allow_shell=1
echo "EXIT=$?"
cat /proc/modules | grep -i kernelsu
```

视频随后又演示了一遍清日志 + `insmod` 的粘贴结果，输出包含两串校验 hash 与 `10173`；画面中无 `EXIT=1` 一类报错，且紧接着进入 KernelSU 管理器验证。

> [!NOTE]
> `allow_shell=1` 是视频中传入的模块参数，用于放行 shell 侧调用；具体语义以所用 KernelSU 版本为准。加载后 `dmesg` 可见 `kernelsu: loaded ...` 一类日志，`/proc/modules` 中可查到模块。

</details>

<details>
<summary><b>C · 验收与授权</b> &nbsp; 视频 00:45–01:01 &nbsp; KernelSU 管理器 / Sukisu / LSPosed</summary>

<br>

- 打开 KernelSU 管理器，视频画面显示 **v3.0.0-r1 (35192-7)**、内核 **4.14.193**，以及 Zygisk Next 1.5.3（高先生）；SELinux 为宽容模式。
- 管理器中为 **Sukisu** 授权，验证 root 请求可用（字幕「可以看到成功授权并启动 Sukisu」）。
- 结尾切到 LSPosed 相关设置：提示「LSPosed 未安装，请先在 Sukisu 中重启恢复」，即模块体系需再配合 Sukisu / LSPosed 环境才能完整使用。

</details>

**与基础篇的关系**：基础篇只给「用户态 `uid=0`」，本节的 LKM 是可选增强，成功加载后才有内核态 root 与 KernelSU 模块体系；但内核模块同样**不写 boot / 不刷分区**，重启后需要重新 `insmod`。

---

## 一键化工具（BBK 一键 Root）

仓库 `源码/` 是一键化 Android 应用源码，成品 APK 发布在 [Releases](https://github.com/mcytd-trumpet/bbkroot/releases)。它把「上半部分（工程模式 / `cmd_skt` 临时 root）」与「下半部分（KernelSU LKM + Sukisu 授权）」串成**点一次按钮即可完成**的链路。

**v4.0 起支持双通道**，两套都保留，首页「执行通道」可手动切换（`自动` / `白名单直连` / `Shizuku 授权`，选择会记住）：

| 模式 | 触发条件 | 连接方式 |
| :--- | :--- | :--- |
| **自动**（默认） | 白名单生效则优先白名单直连；否则回退 Shizuku | — |
| **白名单直连** | 手动选择且包名命中固件白名单（本应用包名即 `com.hpplay.happycast`）、signature 权限已授予 | 应用进程直接执行 `nativeLibraryDir/libcli64.so` 连 `cmd_skt`，**不需要 Shizuku 授权**；固件不支持时仍自动回退 Shizuku |
| **Shizuku 授权** | 手动选择（即使固件白名单生效也强制走 Shizuku） | 沿用 v3.x 的 Shizuku `newProcess` 链路（需在 Shizuku / Shizuku+ 中授权本应用） |

| 项 | 值 |
| :--- | :--- |
| 应用名 | BBK 一键 Root |
| 包名 | `com.hpplay.happycast`（v4.0 起；利用 EEBBK 固件 `BPackageService.isWhiteThirdApp` 白名单后门，见下节） |
| 版本 | 4.3（versionCode 24） |
| ABI / 最低系统 | arm64-v8a / Android 8.0（minSdk 26，targetSdk 34） |
| 内置资源 | `assets/kernelsu.ko`（vermagic `4.14.193`）、`assets/ksud`、`res/raw/demo.mp4`（480P 实机演示，187 KB）、`assets/rish*`、`libcli64.so`、`libchid.so`、`libterm.so` |
| 签名 | 固定测试 keystore（仅供测试，非发布签名） |

> [!IMPORTANT]
> **白名单模式的两个固件坑（v4.1 实测修正）**
> - **存储**：EEBBK 固件里只给「所有文件访问权限」（`MANAGE_EXTERNAL_STORAGE` / `WRITE_MEDIA_STORAGE`）是"光杆司令"，`isExternalStorageManager=true` 仍写不了 `/sdcard/Download/result`（EACCES）；必须真正授予 `READ/WRITE_EXTERNAL_STORAGE` 运行时权限。v4.2 启动即弹系统存储授权框（用户可见），同时后台用白名单放行的 `GRANT_RUNTIME_PERMISSIONS` 执行 `pm grant` 兜底；首页状态卡新增「存储权限」行（未授予可点击申请），终端开局打印 `READ_EXTERNAL_STORAGE / WRITE_EXTERNAL_STORAGE` 实时状态。
> - **`socket creation failed: Permission denied` 不是存储问题**：该报错发生在创建/连接 `cmd_skt` 时。应用已能走到这一步说明存储权限已可用；EACCES 多数是 SELinux 拒绝 `untrusted_app` 连 `cmd_skt`，或 `cmd_skt` 尚未就绪。可在工程模式 shell 里 `dmesg | grep -i avc` 查看拒绝记录。
> - **执行路径**：Android 10+ W^X 禁止应用进程执行可写私有目录文件，`/data/data/<pkg>/files/cli64` 会直接 `error=13, Permission denied`；白名单直连固定执行 `nativeLibraryDir/libcli64.so`（app_lib_file 可执行）。
> - **cmd_skt 会话每次开机只有一次**：重启后 `persist.sys.cmdservice.enable` 会回到 `disable`，要在工程模式重新执行两行；若连接被系统看门狗掐断，重连无效，必须先重启设备（重置看门狗与内存偏移量）再重新触发。应用不做反复重连，失败会直接给出该提示。

> [!IMPORTANT]
> **安装注意（v3.x → v4.0）**
> - 包名已从 `af.shizuku.poc` 改为 `com.hpplay.happycast`，**不能覆盖安装**。请先 `adb uninstall af.shizuku.poc`（或手动卸载旧版）再装 v4.0。
> - 若设备预装了同包名应用（`com.hpplay.happycast`），会因签名不同而安装失败，需先卸载预装版（或在无该应用的 EEBBK 设备上安装）。
> - 回退 Shizuku 模式时，Shizuku 授权要**重新给新包名** `com.hpplay.happycast`。

**前置：工程模式 Adb shell（手动两行，只做一次）**

打开「紫光展锐工程模式 → Adb shell」，在两个输入框里分别填入：

```text
/data/data/com.hpplay.happycast/files/cli64
setprop persist.sys.cmdservice.enable enable
```

两个「开始」**同时点**，直到结果区出现 `Connected to the server.` 即成功。

> [!IMPORTANT]
> 第一行必须是本应用私有目录里的 `cli64` 真实路径（应用安装后会自动释放并 `chmod 0755`、放开目录 o+x）。
> **`/data/local/tmp` 下不可用**：权限不够，即使手动 `chmod 755` 也无效。
> 白名单直连模式下由应用自己执行同一个 `cli64` 连 `cmd_skt`，若固件已把 `persist.sys.cmdservice.enable` 置为 `enable` 可跳过此步；不确定就照做一次。
> 应用首页「▶ 观看工程模式演示（480P）」内置了这段实机操作录像，可直接对照。

**一键流程**

1. **选路**：应用启动即用 `Whitelist.active()` 探测——包名命中白名单且至少一项 signature 权限已授予 → 走白名单直连（跳过 Shizuku 连接与授权检查，首页/终端显示「白名单直连」）；否则走原 Shizuku 链路
2. 上半部分：`cli64 → id (uid=0) → setenforce 0 → 执行 libshizuku.so 把 root 交给原版 Shizuku`
   - 白名单直连下 `cli64` 在应用进程内执行，通道 `uid=0`（`gid` 可能仍为 1000，授权校验只要求 `uid=0`）；`setenforce 0` / `libshizuku.so` 交接失败不阻断，直接进 LKM 加载
   - Shizuku 模式下则**等待 binder 恢复**：Shizuku 从 system 切到 root 时 binder 会中断并自行恢复；应用延迟约 3 秒后轮询 `Shizuku.getUid()`，确认恢复为 `uid=0` 再继续
3. **跳过 rish / libchid.so**：交接后 rish 的 `REQUEST_BINDER` 容易 `Request timeout`，改为 `libterm` 直接起独立 root shell（白名单模式下用 `local`/`root` 会话），先执行 `id` 校验身份，不是 root 就不加载；也不再传回 Shizuku / Shizuku+
4. `ksud` 与 `kernelsu.ko` 释放到应用私有目录 `/data/data/com.hpplay.happycast/files/`，`ksud` 设 `0755`；**不再复制到 `/data/local/tmp`**，用 `pm path com.hpplay.happycast` 确认包名后直接执行私有目录里的路径
5. **每次加载前复查**：`/proc/modules` 已有 `kernelsu` 则直接跳过 `insmod`；`pm path` 确认包名；`ksud` 缺 x 位则自动 `chmod 0755`、KO 须可读；再执行 `uname -r` 并在应用侧读取 KO 的 `vermagic=` 严格比对，不匹配绝不 `insmod`（防内核恐慌）
6. 按内核版本分流：

   | 设备内核 | 处理 |
   | :--- | :--- |
   | `4.14.193`（与内置 KO 匹配） | 直接使用私有目录里的 `kernelsu.ko`，执行下方四行命令，失败最多重试 **3 次**，每次带出 `dmesg`；3 次仍失败后提供「**手动导入 KO 文件**」 |
   | 其他版本 | **跳过内置 KO**，通过 GitHub API 检索本仓库 `kernelsu/` 目录与最近 Releases 中的 `.ko`，按文件名/vermagic 下载匹配模块并尝试加载（同样最多 3 次）；仓库无匹配时**不执行任何 `insmod`**，直接让用户导入自己的 KO |

   ```bash
   dmesg -c >/dev/null 2>&1
   /data/data/com.hpplay.happycast/files/ksud insmod /data/data/com.hpplay.happycast/files/kernelsu.ko allow_shell=1
   echo "EXIT=$?"
   cat /proc/modules | grep -i kernelsu
   ```

7. 加载成功后探测并拉起 SukiSU / KernelSU 管理器（`com.sukisu.nova.ui` 等），由内核加冕为 manager、授权 Sukisu
8. 手动导入的 KO 同样先校验 `vermagic`，与设备内核不一致时直接拒绝加载并提示原因

> [!NOTE]
> 前置条件：EEBBK 固件白名单生效时无需 Shizuku 授权；其他设备需先在 Shizuku / Shizuku+ 中授权 `com.hpplay.happycast`。设备上需已安装 SukiSU / KernelSU 管理器；仓库检索需要联网（已声明 `INTERNET` 权限）。`kernelsu.ko` 与设备内核强绑定，错配 `insmod` 可能导致内核恐慌，因此应用在任何加载动作前都会校验 `uname -r` 与 KO 的 `vermagic`。会话与模块重启即失效，需重新一键执行。
> 白名单模式下还会尝试用 `MANAGE_APP_OPS_MODES` 自开 `android:manage_external_storage`，用 `WRITE_MEDIA_STORAGE` / `MANAGE_EXTERNAL_STORAGE` 写 `/sdcard/Download/` 结果日志。

**给其他内核适配**：把匹配内核版本的 `kernelsu.ko` 按 `kernelsu-<uname -r>.ko` 命名上传到本仓库 `kernelsu/` 目录（或作为 Release 资产），应用即可自动检索、下载并校验加载。

**本地构建**（无 Gradle / NDK 依赖）：

```bash
cd 源码 && ./build.sh
# 依赖 JDK 17+、Android SDK build-tools 34.0.0、platforms/android-34、clang
# 产物：源码/BBKOneRoot.apk
```

---

## PackageManager 签名白名单后门（EEBBK 固件）

EEBBK 学习机固件（Android 13 / API 33）的 `services.jar` 中，`BPackageService.isWhiteThirdApp(pkg)` **只比较包名字符串**，完全不校验证书签名：

```java
public static boolean isWhiteThirdApp(String pkg) {
    return "com.hpplay.happycast".equals(pkg) || "com.tencent.wemeet.app".equals(pkg);
}
```

该判定被接入 6 个签名/权限检查点（`verifySignatures` 2 处、`grantSignaturePermission` 2 处、`restorePermissionState`、`preparePackageLI`、`reconcilePackagesLocked`），因此**任意自签名 APK** 只要包名为上述两者之一，就会在 `grantSignaturePermission` 中被判为 `allowed`，获得 signature 级权限：

| 已验证能力 | 边界（拿不到） |
| :--- | :--- |
| 静默安装 / 卸载任意 APK（`INSTALL_PACKAGES`、`DELETE_PACKAGES`） | ❌ 进程 UID 仍是普通应用（10xxx），不是 `uid=0`，也不能加入 `android.uid.system` |
| 读写 `Settings.Global / Secure`（`WRITE_SECURE_SETTINGS`） | ❌ SELinux 域仍是 `untrusted_app`，不能访问 only-system 接口与文件 |
| 读取特权电话状态（`READ_PRIVILEGED_PHONE_STATE`） | ❌ 不能替代系统签名，也不能修改系统分区 |
| 权限在重启后保持（`restorePermissionState` 同样放行） | ❌ 包名白名单 + `sharedUserId="android.uid.system"` 会被 lineage 校验拒绝 |

完整代码还原、实测数据与修复建议见 [docs/EEBBK-PackageManager-签名白名单后门实测报告.md](docs/EEBBK-PackageManager-签名白名单后门实测报告.md)。

> [!WARNING]
> 这是固件侧的代码级后门，不是设计内能力；能拿到的是 signature 权限而非 root，且任何本地 APK 都可利用，用完建议向厂商反馈或刷回修复版固件。

---

## 速查表

按出现顺序整理。属性值在画面里被键盘挡住一部分，已按可见片段还原。

| 命令 / 路径 | 出现位置 | 作用 |
| :--- | :--- | :--- |
| `/data/app/~~…==/com.mcporter.app-…==/lib/arm64/libcli-pie.so` | 工程模式 · Adb shell 第 1 行 | 启动 CLI 客户端连本机 cmdservice；base64 段每次安装都不同 |
| `setprop persist.sys.cmdservice.enable enable` | 工程模式 · Adb shell 第 2 行 | 打开展锐 cmdservice 开关 |
| `Connected to the server.` | Command result | 连接成功的唯一标志，没这行就还没拿到 shell |
| `setenforce 0` | 终端 | 关闭 SELinux 强制模式，放行跨域访问 |
| `./su` | 终端 · 文件夹 `123` | 切到 `uid=0 / gid=0`，即「借来的 root」 |
| `whoami` | 终端 | 输出 `root` 即验证通过 |
| `/data/local/tmp/su` | Shizuku+ → 设置 → 启动 | 「自定义 su 命令」，SU 桥接的出口 |
| `chid`（`libchid.so`） | 进阶篇 · cmd_skt 接管后 | 把 `gid=1000(system)` 归零，补齐完整 root |
| `dmesg -c >/dev/null 2>&1` | 进阶篇 · 加载前 | 清空内核日志，便于事后看 `insmod` 报错 |
| `/data/local/tmp/ksud insmod /data/local/tmp/kernelsu.ko allow_shell=1` | 进阶篇 · 终端 | 动态加载 KernelSU 内核模块 |
| `cat /proc/modules \| grep -i kernelsu` | 进阶篇 · 加载后 | 确认模块已挂载 |

**最小心跳路径**（照抄前先把两处路径换成自己的）：

```bash
# 1. 工程模式 Adb shell 内
/data/app/~~<hash>==/com.mcporter.app-<hash>==/lib/arm64/libcli-pie.so
setprop persist.sys.cmdservice.enable enable
# → 两个「开始」同时点，等 Connected to the server.

# 2. 连上后的交互 shell 内
setenforce 0
cd /storage/emulated/0/123
./su
whoami          # 期望输出 root

# 3. ShizukuPlus → 设置 → 启动 → 自定义 su 命令
/data/local/tmp/su

# 4. 进阶：把 kernelsu/ 下两个文件推到 /data/local/tmp/ 后
dmesg -c >/dev/null 2>&1
/data/local/tmp/ksud insmod /data/local/tmp/kernelsu.ko allow_shell=1
echo "EXIT=$?"
cat /proc/modules | grep -i kernelsu
```

---

## 横向对比

同样是「拿到 root」，三者的实现层级完全不同。进阶篇把 KernelSU LKM 从「需要刷 boot」变成了「借 shell 动态 `insmod`」，因此这里按**动态加载**口径对比。

| 维度 | 本方案（工程模式 + Shizuku） | KernelSU（LKM · 进阶篇动态加载） | Magisk |
| :--- | :--- | :--- | :--- |
| 持久性 | ⚠️ 重启即失效 | ⚠️ 动态加载重启即失效；若源码内置 / 刷入则持久 | ✅ 持久 |
| 改动分区 | ✅ 不改 | ✅ 动态 `insmod` 不改；刷入方式需改 boot / init_boot | ⚠️ 改 boot |
| 变砖风险 | ✅ 低（不写盘） | ✅ 动态加载低；刷入方式需处理 AVB | ⚠️ 同上 |
| 前提条件 | 工程模式可用、cmdservice 未被裁 | 已拿到 `uid=0 / gid=0` shell，且 `kernelsu.ko` 与本设备内核匹配 | 能解 BL、能刷 boot |
| root 真实层级 | ⚠️ 用户态 `uid=0`（借壳） | ✅ 内核态 | ✅ 内核态 |
| 模块体系 | ❌ 无 | ✅ 有（KernelSU 管理器 + Sukisu 等配套） | ✅ 有 + Zygisk |
| 被检测难度 | ⚠️ 较易（su 路径、SELinux 状态） | 可配合隐藏 | 可配合隐藏 |

---

## 风险清单

「不改盘」不等于「没风险」。作者自己留了一句「教程并不适用全部最新机型」，动手前请读完这几条。

| 风险 | 说明 |
| :--- | :--- |
| 🔴 **cmdservice 是调试后门** | 属性一旦置位，同机其他程序也可能顺着这个口子提权。用完请重启，别长期开着 |
| 🔴 **SELinux 关了就全关了** | `setenforce 0` 之后，域隔离与 `/data` 访问控制一起降级，恶意软件同样受益 |
| 🔴 **账户与支付** | 临时 root 期间，任何拿到 su 的程序都能读应用私有目录。别在主用机、别在登录着支付与学习账号的设备上开 |
| 🟠 **保修与 OTA** | 虽不改分区，但动的是系统属性，部分厂商会在 OTA 校验或售后检测时判定为「非正常使用」 |
| 🟠 **机型 / 固件差异极大** | 新批次固件可能删掉工程模式入口、改掉属性名，或把 Adb shell 换成只读版。照抄大概率卡在某一步 |
| 🟡 **「这回是真的」意味着之前有假的** | 这类教程在短视频平台大量互相抄袭、过期失效。请以画面里的具体路径与返回值为准，而不是标题 |

---

## 适配判断

### 紫光展锐 T610 / 内核 4.14 视角

| 为什么这条路反而更现实 | 说明 |
| :--- | :--- |
| 常规 KernelSU 安装门槛高 | 官方 LKM 主要面向 GKI；4.14 这类 non-GKI 通常要编进内核源码后重刷，或解 BL 刷 boot |
| 本方案不碰内核、不碰 boot | 走「平台调试口 + 用户态 su」，与内核版本无关，只与固件是否留着工程模式有关 |
| 进阶篇用 `ksud insmod` 绕开了刷机 | 视频在 4.14.193 内核上用 `allow_shell=1` 直接加载了匹配的 `kernelsu.ko`，重启失效、随时可退回基础篇 |
| 与 Shizuku 权限委托路线天然对齐 | 视频第 4、5 步就是「把服务以 root 跑起来，再借给普通 App」的完整链路 |

### 动手前先验证三件事

- [ ] **入口还在吗**：Activity启动器能否列出「紫光展锐工程模式」，其内是否有 `Adb shell`
- [ ] **属性可写吗**：`setprop persist.sys.cmdservice.enable` 是否被 SELinux 或属性上下文拒绝
- [ ] **客户端能跑吗**：`libcli-pie.so` 是否与 arm64 ABI 匹配，能否返回 `Connected to the server.`

### 复现清单

- [ ] 备份数据，确认是备用机
- [ ] 找到工程模式入口，确认 `Adb shell` 可交互
- [ ] 用 `pm path` 取到真实的 `libcli-pie.so` 路径
- [ ] 两个「开始」同时点 → 出现 `Connected`
- [ ] `setenforce 0` 返回正常
- [ ] `./su` + `whoami` 输出 root
- [ ] Shizuku+ 自定义 su 命令填 `/data/local/tmp/su`
- [ ] MT 管理器能读 `/data`，收工重启

> [!TIP]
> 建议先在备用机把「连接成功 → setenforce 0 → ./su → whoami」四步跑通，再考虑在主设备复现。

---

## 常见问题

<details>
<summary><b>为什么必须用 ShizukuPlus，原版不行？</b></summary>

<br>

原版 Shizuku 只提供「以 root 运行服务」和 `rish` 终端，没有把 `su` 借给第三方 App 的桥接层。视频用的是 ShizukuPlus 的「自定义 su 命令」，所以要把原版停掉，避免两个服务抢同一个授权通道。

</details>

<details>
<summary><b>为什么第 7 步要先关 SELinux？</b></summary>

<br>

`su` 与 Shizuku 的守护进程分属不同 SELinux 域，Enforcing 状态下跨域访问 `/data` 会被拒绝。`setenforce 0` 把整个系统降为 Permissive，才能让这条链路走通。这是「能用但不安全」的做法，也是整套方案最该被诟病的一步。

</details>

<details>
<summary><b>重启之后要重做哪些步骤？</b></summary>

<br>

理论上全部：`cmdservice` 属性虽然写在 `persist.*`，但服务进程与 Shizuku 都已退出，SELinux 也回到 Enforcing。实际是否需要重新 `setprop` 取决于固件对 `persist.sys.cmdservice.enable` 的处理，请在下次开机后用 `getprop` 先查一眼再决定。

</details>

<details>
<summary><b>没有出现 Connected 怎么办？</b></summary>

<br>

按可能性排序：① `libcli-pie.so` 路径写错（base64 段不是你的）→ 用 `pm path` 重取；② 属性没写进去 → 换 `1` / `true` 再试；③ 客户端与 ABI 不匹配 → 确认是 `lib/arm64`；④ 固件已裁掉 cmdservice → 这条路在你机器上走不通。

</details>

<details>
<summary><b>能做成开机自启 / 持久化吗？</b></summary>

<br>

视频没做，也不建议做。要持久化就得往 `/data` 写脚本或改 init，那等于把「可逆」这个唯一优点丢掉，还会引入被 OTA 校验发现的风险。

</details>

<details>
<summary><b>会不会变砖？</b></summary>

<br>

这套流程不写 boot / init_boot / system，正常操作不会 brick。真正的坑是：开着 Permissive + cmdservice 长期使用，被恶意应用利用；以及误删系统应用导致无法开机。前者是安全问题，后者是操作问题。

</details>

---

## 关于这份文档

- **素材来源**：基础篇取自抖音视频《步步高临时 root 教程（这回是真的）》，作者 @没有灵感的兔子；进阶篇取自 B 站同名作者视频《，》（BV1tVUfzEEwj，2026-12-21）。
- **解析方法**：基础篇每 2 秒抽 1 帧（共 51 帧），进阶篇按 1–2 s 间隔抽帧，逐帧读画面内的 UI 文字与字幕，再按时间轴重组。
- **未做的事**：**没有在实机上验证**。命令与路径均来自画面转录，未见到的部分不做补全。
- **图片**：`assets/` 下 10 张关键帧均为原片截图，版权归原作者，仅作技术记录；时间码即抽帧位置，可能与实际播放有 ±2 s 偏差。
- **随附文件**：`kernelsu/` 下的 `kernelsu.ko` 与 `ksud` 为进阶篇作者所用 arm64 文件，来自用户提供的资源包；不保证跨机型 / 跨内核通用。
- **仓库形态**：纯 Markdown + 截图 + 二进制资源，**没有 HTML / CSS / JS**，GitHub 直接渲染，无需构建与部署。

<details>
<summary><b>为什么不用网页？</b></summary>

<br>

GitHub 的 README 渲染器支持一部分 HTML 标签（`div` `details` `table` `kbd` `img` `sub` 等，带 `align` / `width` 属性），足够做出分层排版、折叠面板与图文混排；但它会**过滤** `style`、`class`、`script`、`iframe`。所以带 CSS 变量、模糊滤镜、滚动动画的页面在 README 里必然失效 —— 与其维护一份「网页版 + 仓库版」两套内容，不如只留 Markdown。

</details>

**目录结构**

```text
bbkroot/
├── README.md                 # 本文件，全部内容都在这里
├── apks/                     # 配套 APK 资源
├── 源码/                     # BBK 一键 Root 应用源码（build.sh + 内置 LKM 资源）
├── kernelsu/                 # 进阶篇 KernelSU LKM 文件（arm64）
│   ├── kernelsu.ko           # 内核模块，需匹配设备内核
│   └── ksud                  # KernelSU 用户态加载器
└── assets/
    ├── cover.jpg             # 视频封面
    ├── step-01-home.jpg      # 00:00 起点
    ├── step-02-browser.jpg   # 00:02 取资源
    ├── step-03-activity.jpg  # 00:12 找入口
    ├── step-04-adbshell.jpg  # 00:24 开洞
    ├── step-05-connected.jpg # 00:26 连上
    ├── step-06-files.jpg     # 00:30 铺现场
    ├── step-07-setenforce.jpg # 00:38 松绑
    ├── step-08-shizuku.jpg   # 00:48 换壳
    ├── step-09-whoami.jpg    # 01:00 落地
    └── step-10-subsuit.jpg   # 01:12 出口
```

---

## 免责声明

本文仅为**技术记录与原理分析**，不构成对任何设备的操作建议。文中方法依赖厂商遗留的调试接口，可能违反设备的使用条款、影响保修，并带来明确的安全风险。请自行评估，后果自负。若你是设备所有者且不希望相关内容被公开，请通过 Issue 联系删除。

<div align="center">

<br>

<sub>解析自抖音 / B 站视频 · 仅供学习交流 · 请勿用于商业用途</sub>
<br>
<sub>如果这份记录帮你少走了几步弯路，点个 ⭐ 就好</sub>
<br>
<sub><a href="https://github.com/mcytd-trumpet/bbkroot">github.com/mcytd-trumpet/bbkroot</a></sub>

</div>
