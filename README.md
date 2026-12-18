# GAOGAO放映厅（GAOGAO Poster Wall）

手搓的安卓海报墙播放器：把 WebDAV 片源（例如 CloudDrive2 挂载的网盘）
扫成海报墙媒体库，海报优先用你自己的 `poster.jpg` / `<视频名>-poster.jpg`，
标题、简介、演员读同目录的 `.nfo`，不依赖在线刮削。

包名 `com.niu.posterwall`，minSdk 26，targetSdk 34，纯 Java 手写界面，
无 AndroidX。v0.6.0 起内置 Chaquopy Python 3.11 运行时（arm64-v8a +
armeabi-v7a 双 ABI，APK 约 31MB），在线页的 py 源在应用内直接运行。

## 功能

- 多个 WebDAV 片源：添加/启用开关/测试连接/浏览目录选起始路径
- 大库扫描：优先一次递归列全库，不支持时逐目录自适应并发；
  边扫边入库、后台扫描、断点续扫（更新/被杀后接着扫）、扫库总结、
  失败文件夹单独重试、`.nfo` 简介后台限速补全
- 海报墙：窗口化渲染（几千部不卡）、2/3/4 列、搜索、分类/片源筛选、
  排序、继续观看、最近添加、NEW 角标、已看角标、收藏
- 详情：大海报、简介、评分/时长/类型/演员胶囊、同演员/同类推荐、
  电视剧季集聚合、重复影片多线路、完整文件名
- 播放：续播、倍速、长按 2×、左右滑快进快退、双击 ±10 秒、
  左滑亮度右滑音量、横竖屏切换与转手机跟随、画面旋转、选集/线路切换、
  外挂 .srt/.ass 字幕、片头片尾跳过、睡眠定时
- ISO/IMG 入库但原生播不了，可用其他播放器打开
- 在线源（自己加，应用不内置任何片源）：TVBox 配置 JSON/XML 采集源、
  type4 服务源、type3 py 源（应用内 Python 运行，含 requests/pycryptodome/bs4）；
  猫源 JS / jar 蜘蛛仍需自有 drpy-node 类服务。py 源是你自己加的代码，
  会在应用内执行，只加信得过的源
- 隐私锁（PIN）、观看记录清空、应用内检查更新（GitHub Releases）
- 4 秒开机画面（小机器人守海报墙，点按可跳过，设置里可关）

片源密码只存在手机本机（应用私有存储），不上传任何服务器。

## 安装与更新

到 Releases 下载最新 APK 安装。应用内「设置 → 软件更新 → 检查更新」
可直接下载新版覆盖安装，设置、已扫索引、收藏和进度都保留。
首次在应用内安装更新时，系统会要求允许本应用「安装未知应用」。

## 自己构建

需要 JDK 17 和 Android SDK（build-tools 34.0.0、platform android-34）：

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_SDK_ROOT=/path/to/android-sdk
./build.sh            # 无 Python 的轻量构建（在线 py 源不可用）
python3 assemble.py   # 含 Python 运行时的完整构建（需先备 Chaquopy 资产，见 assemble.py 头注释）
```

签名用脚本同目录的 `debug.keystore`，不存在时自动生成一个 debug 签名。
注意：**应用内更新只能覆盖安装同签名构建**。自己构建请保管好自己的
keystore，不要提交进仓库（`.gitignore` 已忽略 `*.keystore`）；
换签名安装会被系统拒绝，只能卸载重装（会丢设置和已扫索引）。

桌面逻辑单测（版本比较、Release 解析、扫描/分组等纯逻辑）：

```bash
javac -encoding UTF-8 -d /tmp/pwtest src/com/niu/posterwall/Core.java test/TestCore.java
java -cp /tmp/pwtest TestCore
```

## 已知限制

- 播放为安卓原生解码：mp4 最稳，mkv 多数可播；rmvb/HDR/杜比视界/
  部分字幕可能播不了，可用外部播放器兜底
- 无在线刮削；没有本地海报/.nfo 的影片显示占位
- 个人手搓项目，未声明开源许可证，仅供个人学习参考

## 在线源（v0.5.1）

底部「在线」入口。应用不内置任何片源配置，所有地址由用户自己填写：

- **TVBox 配置**：填配置 URL 后解析 sites 列表。type=1（MacCMS JSON 采集接口）
  与 type=0（MacCMS XML 采集接口）可直接用：分类 / 列表 / 搜索 / 详情 / 选集，
  m3u8/mp4 直链用内置播放器播放（带 User-Agent/Referer）。加密或压缩的配置暂不支持。
- **猫源（CatPaw JS）/ py 源 / jar 蜘蛛**：本应用是纯 Java 原生应用，没有
  JS/Python/dex 蜘蛛运行时，**本地不能直接运行** type=3 源。需接用户自有的
  CatPawOpen / drpy-node 类 HTTP 服务：在「猫源 / py源服务」填服务根地址
  （自动拼 `/config/1`）或完整配置地址，加载出的 type=4 服务源可直接进：
  分类 / 列表 / 搜索 / 详情 / 选集，播放时向服务要直链（带返回的 header）。
- 本地 115/WebDAV 海报墙不受影响。


## 第三方组件

- Chaquopy 16.0.0（MIT）+ CPython 3.11（PSF License）
- requests（Apache-2.0）、urllib3（MIT）、certifi（MPL-2.0）、
  charset-normalizer（MIT）、idna（BSD）、pycryptodome（BSD/公有领域）、
  beautifulsoup4（MIT）、soupsieve（MIT）
