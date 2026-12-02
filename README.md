# 豆包改字（Doubao Text Mod）

一个 LSPosed 模块，给豆包客户端（`com.larus.nova`）加上三件事：**改字**、**导出上下文**、**悬浮球**。全部代码在本仓库，Java 编写，不含任何密钥与私有配置。

---

## ⚠️ 免责声明（请先读完再用）

1. 本项目为个人学习与自用备份工具，**与豆包官方、字节跳动及任何关联公司无关**，未获授权，也不代表官方立场。
2. 模块只读写**你自己手机上、你自己账号的本地数据**，不联网上传，不采集他人信息，不提供任何破解付费、绕过风控、批量刷量、伪造他人消息的能力。
3. 修改客户端行为**可能违反豆包的服务条款**，存在**账号被限制、功能被降级、甚至被封禁**的风险。是否使用由你自行判断，**一切后果由使用者自负，与作者无关**。
4. 如果你所在地区或账号环境不允许此类修改，**请在 24 小时内卸载本模块并恢复官方客户端**（`pm uninstall com.doubao.textmod`，再覆盖安装官方包）。继续安装或使用，即视为你已阅读并接受上述全部风险。
5. 请勿将本项目用于商业分发、二次售卖、引流或任何违反当地法律法规的用途。仓库以 MIT 协议开源，作者不对任何衍生使用负责。

---

## 功能

### 1. 改字（显示层 + 数据层）

- 长按任意文本 → 弹出输入框 → 改成新内容。
- 同时 hook `TextView.setText`、消息 `*Block` 构造器、`SQLiteStatement.bindString`，**界面上改、数据库里也改**，回传后对方看到的也是改后的文本。
- 采用 **DexKit** 自动扫描并挂载消息块类（`com.larus.im` 下 `*Block` 家族，实测 75 个），App 版本小升级不需要重新手动适配；首次启动会弹窗显示扫描过程与挂载数量，完成后自动重启目标进程。

### 2. 上下文导出（Markdown）

- 悬浮球 → 面板 → 选择会话 → 导出。
- 支持**当前会话**和**全部会话**；会话列表可滚动，纯聊天的「豆包」会话固定排第一位。
- 文件名用**会话名**（非法字符已替换、超长截断），后面跟导出时间，例如 `豆包_20261203_025231.md`。
- 自动排除工具调用类消息（文件操作 / 代码执行 / 引用等 block 类型）。
- 超长单条消息按 200000 字符分块读取，避免 `SQLiteBlobTooBigException`。
- 导出末尾附**记忆片段**：模块会把 App 从服务端同步下来的记忆列表（`id / 正文 / 日期`）缓存到本地，导出时按时间列出，并标注缓存同步时间。

输出目录默认：

```
/storage/emulated/0/Android/data/com.larus.nova/files/DoubaoExport/
```

### 3. 悬浮球

- 44dp 圆形，半透明，蓝色描边；可拖动，松手自动吸附到最近屏幕边缘（180ms 缓动），竖直方向自动夹在屏幕内。
- 短按打开导出面板，长按（≥600ms 且未移动）打开「选择要修改的消息」列表。
- 所有弹窗统一皮肤：深色渐变卡片 + 蓝色描边 + 圆角按钮。

### 4. 首次启动说明

首次进入会弹一次说明卡片，写明「只读取本地数据库、只提供导出、不修改客户端本身」；点「我知道了」后进入 DexKit 扫描流程。

---

## 环境要求

- Android 12 及以上（在 Android 16 / 24018RPACC 平板上实测）
- 已装 **LSPosed**（KernelSU 或 Magisk 环境均可），模块作用域勾选 `com.larus.nova`
- 豆包客户端版本：**16.0.0（versionCode 16000040）** 实测可用；其他版本类名可能变化，需要重新验证过滤规则
- 编译环境：JDK 17+、Android SDK 34、Gradle 8.7

---

## 编译

仓库未附带 gradle wrapper，请用 Gradle 8.7 直接构建（或本地执行 `gradle wrapper --gradle-version 8.7` 生成）：

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
gradle assembleDebug        # 调试包，可直接装机测试
gradle assembleRelease      # 发布包，需自行提供签名（见下）
```

发布签名通过环境变量传入，仓库不含 keystore：

```bash
export KEYSTORE_FILE=/abs/path/your.jks
export KEYSTORE_PASSWORD=***
export KEY_ALIAS=***
export KEY_PASSWORD=***
```

产物：`app/build/outputs/apk/release/app-release.apk`

### 安装（不重启手机）

```bash
adb push app-release.apk /data/local/tmp/mod.apk
adb shell su -c "pm install -r /data/local/tmp/mod.apk"
# LSPosed 里勾选作用域后，杀掉目标进程让它重新加载模块
adb shell su -c "kill -9 $(adb shell pidof com.larus.nova)"
adb shell am start -n com.larus.nova/com.larus.home.impl.alias.AliasActivity1
```

如果 LSPosed 记录的 `apk_path` 仍是旧路径（覆盖安装后路径会变），需要同步更新 `/data/adb/lspd/config/modules_config.db` 中 `modules` 表对应行，然后重启目标进程。

---

## 使用

1. 装好模块，LSPosed 勾选 `com.larus.nova`，杀掉豆包进程后重新打开。
2. 首次进入会看到说明弹窗与 DexKit 扫描弹窗，扫描完成后模块自动重启豆包进程。
3. 屏幕左侧出现蓝色悬浮球：
   - 短按 → 导出面板（选择会话 / 输出目录 / 导出）
   - 长按 → 选择要修改的消息 → 输入新文本 → 保存
4. 想在导出里带上记忆：先在豆包「设置 → 记忆」里让列表加载一次（记忆超过 5 条时往下滑到底，模块会继续并入缓存），然后导出。

也可以直接用广播触发导出（方便脚本化）：

```bash
adb shell am broadcast -a com.doubao.textmod.EXPORT --ez all false   # 当前会话
adb shell am broadcast -a com.doubao.textmod.EXPORT --ez all true    # 全部会话
```

---

## 目录结构

```
app/src/main/java/com/doubao/textmod/
├── XposedInit.java      # 入口：setText / 长按 / BlockHook / 广播 / 悬浮球挂载
├── TextOverride.java    # 文本改写规则与旁路控制
├── BlockHook.java       # DexKit 扫描 + 消息块构造器 hook
├── Export.java          # 数据库读取与 Markdown 导出（含记忆片段）
├── MemoryProbe.java     # 记忆条目抓取与本地缓存
├── FloatBall.java       # 悬浮球、导出面板、贴边动画
├── Ui.java              # 长按菜单 / 消息选择 / 文本编辑 / 导出结果
├── Skin.java            # 统一弹窗皮肤（卡片、按钮、输入框、单选）
├── StartupUi.java       # 首启说明弹窗 + 扫描进度弹窗
└── MainActivity.java    # 模块自身的说明页
```

数据落点（只读，不改动官方库结构）：

- 会话库：`/data/user/0/com.larus.nova/databases/im_database_*`（表 `im_conversation` / `im_message` / `im_bot`）
- 记忆缓存（模块自己写）：`/data/user/0/com.larus.nova/files/memory_cache.json`
- 导出文件：`/storage/emulated/0/Android/data/com.larus.nova/files/DoubaoExport/`

---

## 已知限制

- 豆包的**记忆条目本身存在服务端**，本地库只有开关配置，所以模块只能在 App 同步记忆列表时抓取；没打开过记忆页时，导出里会明确写「本次没有读到本地缓存的记忆列表」，而不是假装没有记忆。
- 记忆缓存**只增不删**：你在 App 里删掉某条记忆，本地缓存仍会保留，直到手动删 `memory_cache.json`。
- 自动适配依赖 DexKit 的类名特征（`*Block`、`MemoryAction`、`ltm.u`），大版本重构后可能需要调整过滤规则。
- 导出只针对当前设备当前账号的本地库，不能导出别人的会话。

---

## License

MIT，见 [LICENSE](LICENSE)。

