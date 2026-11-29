<div align="center">

<img src="assets/cover.jpg" width="600" alt="视频封面：步步高临时 root 教程">

<h1>步步高 · 临时 root</h1>

<h3>不刷 boot、不动分区的「借道式」root</h3>

<p>借紫光展锐工程模式拿到一个高权限 shell，用它把 Shizuku 以 root 身份拉起来，再通过 ShizukuPlus 的 SU 桥接，把 <code>uid=0</code> 借给普通 App。重启即失效 —— 所以叫「临时」。</p>

<p>
<kbd>Android 8.1+</kbd>&nbsp;
<kbd>arm64-v8a</kbd>&nbsp;
<kbd>UNISOC / 紫光展锐</kbd>&nbsp;
<kbd>ShizukuPlus</kbd>
</p>

<p>
<a href="#三十秒读懂">读懂</a> ·
<a href="#原理">原理</a> ·
<a href="#完整步骤">步骤</a> ·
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
| 谁适合看 | 机器上 KernelSU 的 LKM 跑不起来（non-GKI 内核）、又不想刷机的折腾党 |

**视频信息**

| 项目 | 内容 |
| :--- | :--- |
| 标题 | 步步高临时 root 教程（这回是真的） |
| 作者 | 抖音 @没有灵感的兔子 |
| 时长 / 画质 | 1:42 · 922×576 |
| 发布 | 2026-11-29 11:10 |
| 解析方式 | 1 fps 抽取 51 帧后逐帧读画面文字，非语音转写 |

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
```

---

## 横向对比

同样是「拿到 root」，三者的实现层级完全不同。看懂这张表，就知道它为什么只能叫「临时」。

| 维度 | 本方案（工程模式 + Shizuku） | KernelSU（LKM） | Magisk |
| :--- | :--- | :--- | :--- |
| 持久性 | ⚠️ 重启即失效 | ✅ 持久，直到刷回原厂 | ✅ 持久 |
| 改动分区 | ✅ 不改 | ⚠️ 改 boot / init_boot 的 ramdisk | ⚠️ 改 boot |
| 变砖风险 | ✅ 低（不写盘） | ⚠️ 需处理 AVB，失误进不去系统 | ⚠️ 同上 |
| 前提条件 | 工程模式可用、cmdservice 未被裁 | GKI 内核，否则需源码集成并能刷机 | 能解 BL、能刷 boot |
| root 真实层级 | ⚠️ 用户态 `uid=0`（借壳） | ✅ 内核态 | ✅ 内核态 |
| 模块体系 | ❌ 无 | ✅ 有 | ✅ 有 + Zygisk |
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
| KernelSU 的 LKM 模式只面向 GKI 内核 | 4.14 属于 non-GKI，只能把 KernelSU 编进内核源码后重刷，门槛高一个数量级 |
| 本方案不碰内核、不碰 boot | 走「平台调试口 + 用户态 su」，与内核版本无关，只与固件是否留着工程模式有关 |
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

- **素材来源**：抖音视频《步步高临时 root 教程（这回是真的）》，作者 @没有灵感的兔子。
- **解析方法**：下载原片后每 2 秒抽 1 帧（共 51 帧），逐帧读画面内的 UI 文字与字幕，再按时间轴重组。
- **未做的事**：**没有在实机上验证**。命令与路径均来自画面转录，未见到的部分不做补全。
- **图片**：`assets/` 下 10 张关键帧均为原片截图，版权归原作者，仅作技术记录；时间码即抽帧位置，可能与实际播放有 ±2 s 偏差。
- **仓库形态**：纯 Markdown + 截图，**没有 HTML / CSS / JS**，GitHub 直接渲染，无需构建与部署。

<details>
<summary><b>为什么不用网页？</b></summary>

<br>

GitHub 的 README 渲染器支持一部分 HTML 标签（`div` `details` `table` `kbd` `img` `sub` 等，带 `align` / `width` 属性），足够做出分层排版、折叠面板与图文混排；但它会**过滤** `style`、`class`、`script`、`iframe`。所以带 CSS 变量、模糊滤镜、滚动动画的页面在 README 里必然失效 —— 与其维护一份「网页版 + 仓库版」两套内容，不如只留 Markdown。

</details>

**目录结构**

```text
bbkroot/
├── README.md                 # 本文件，全部内容都在这里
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

<sub>解析自抖音视频 · 仅供学习交流 · 请勿用于商业用途</sub>
<br>
<sub>如果这份记录帮你少走了几步弯路，点个 ⭐ 就好</sub>
<br>
<sub><a href="https://github.com/mcytd-trumpet/bbkroot">github.com/mcytd-trumpet/bbkroot</a></sub>

</div>
