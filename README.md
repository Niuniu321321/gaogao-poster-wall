# GAOGAO放映厅（GAOGAO Poster Wall）

手搓的安卓海报墙播放器：把 WebDAV 片源（例如 CloudDrive2 挂载的网盘）
扫成海报墙媒体库，海报优先用你自己的 `poster.jpg` / `<视频名>-poster.jpg`，
标题、简介、演员读同目录的 `.nfo`，不依赖在线刮削。

包名 `com.niu.posterwall`，minSdk 26，targetSdk 34，纯 Java 手写界面，
无 Gradle、无 AndroidX、无第三方依赖。

## 功能

- 多个 WebDAV 片源：添加/启用开关/测试连接/浏览目录选起始路径
- 大库扫描：优先一次递归列全库，不支持时逐目录自适应并发；
  边扫边入库、后台扫描、断点续扫（更新/被杀后接着扫）、扫库总结、
  失败文件夹单独重试、`.nfo` 简介后台限速补全
- 海报墙：窗口化渲染（几千部不卡）、2/3/4 列、搜索、分类/片源筛选、
  排序、继续观看、最近添加、NEW 角标、已看角标、收藏
- 详情（本地/在线统一）：海报模糊压暗头图+大标题、继续播放进度胶囊、
  收藏/喜欢/更多、简介两行折叠、评分徽章、播放资源区（季/线路胶囊、
  1-10 区间胶囊、全宽选集行卡）、同演员/同类推荐、完整文件名
- 播放：续播、倍速、长按 2×、左右滑快进快退、双击 ±10 秒、
  左滑亮度右滑音量、横竖屏切换与转手机跟随、画面旋转、选集/线路切换、
  外挂 .srt/.ass 字幕、片头片尾跳过、睡眠定时
- ISO/IMG 入库但原生播不了，可用其他播放器打开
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
./build.sh            # 产物 ./gaogao-poster-wall-v0.4.18.apk，可用 OUT= 指定路径
```

签名用脚本同目录的 `debug.keystore`，不存在时自动生成一个 debug 签名。
注意：**应用内更新只能覆盖安装同签名构建**。自己构建请保管好自己的
keystore，不要提交进仓库（`.gitignore` 已忽略 `*.keystore`）；
换签名安装会被系统拒绝，只能卸载重装（会丢设置和已扫索引）。

带 Python 运行时的完整包用 `assemble.py` 组装（Chaquopy 制品与轮子
放在 `~/workspace/tools/chaquopy/`）。注意原生依赖轮子不能漏：
lxml 需要 `chaquopy-libxml2` + `chaquopy-libxslt`，cffi 需要
`chaquopy-libffi`（双 ABI，来自 chaquo.com/pypi-13.1），
`assemble.py` 会断言 `chaquopy/lib/*.so` 齐全，缺了直接报错。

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
