# 简洁白板

一款在 **Android/Termux 上纯命令行编译**的轻量白板 App：随手写画、几何图形、独立流程图模块、画布库管理。无 Gradle、无第三方依赖、无存储权限，APK 仅约 50KB。

## 功能

- **白板**：画笔 / 橡皮 / 直线 / 箭头 / 矩形 / 椭圆，笔迹实时渲染、贝塞尔平滑
- **画布缩放平移**：任意工具下双指捏合缩放（20%–800%），右下角缩放塔（＋ / 复位 / － / 实时比例）
- **调色**：莫兰迪色板快选 + HSV 色轮自定义 + 取色器（吸取画布任意像素）
- **纸底色**：8 种预设纸色（含黑板色）+ 色轮任选，橡皮自动跟随底色
- **流程图**（独立模块、独立存档）：矩形 / 圆角 / 菱形 / 椭圆节点，拖动布局、连线带标签、画布平移缩放；一键**插入白板**（图片可拖动、双指缩放）
- **画布库**：文件夹分组，画布命名 / 重命名 / 移动 / 删除，自动保存、记住上次画布
- **两种画布**：无限画布（自由扩展）/ A4 画布（210:297，超界裁切，整页导出）
- **导出**：PNG 图片（按内容包围盒 / A4 整页渲染）；Markdown（内嵌图片引用 + 每张流程图的 Mermaid 源码），走系统文件选择器（SAF），零权限
- **UI**：暖纸白 + 灰绿 / 暖沙柔和色系，圆角胶囊按钮，卡片式画布库

## 安装

下载 [`dist/simple-whiteboard.apk`](dist/simple-whiteboard.apk) 安装即可（minSdk 21 / targetSdk 28，Android 5.0+）。

## 在 Termux 中构建

无需 Android Studio，全部工具链为 Termux 原生 ARM 包：

```bash
pkg install openjdk-17 aapt aapt2 apksigner d8 ecj fmt zip curl unzip
bash tools/fetch-android-jar.sh   # 下载 API 28 android.jar（Google 官方源）
bash build.sh                     # aapt2 → ecj → d8 → zipalign → apksigner
termux-open build/whiteboard.apk  # 调起系统安装器
```

构建流水线：`aapt2 compile/link` → `ecj`（Java 7 兼容）→ `d8` → `zipalign` → `apksigner`（v1+v2+v3 签名，密钥自动生成于 `build/debug.keystore`）。

> 提示：vivo 等机型若从 Termux 直接安装提示"解析失败"，把 APK 复制到 `/sdcard/Download` 后用系统文件管理器安装。

## 项目结构

```
AndroidManifest.xml      清单（简洁白板 / 流程图 / 画布库 三个 Activity）
build.sh                 一键构建脚本
src/com/dsh/whiteboard/
  MainActivity.java      白板主界面 + 调色/导出/画布切换
  WhiteboardView.java    白板绘制引擎（画布变换/实时笔迹/取色/持久化）
  FlowchartActivity.java 流程图模块界面
  FlowchartView.java     流程图引擎（节点/连线/Mermaid 生成）
  LibraryActivity.java   画布库管理界面
  Library.java           文件夹/画布元数据
  ColorWheelView.java    HSV 色轮控件
  ExportUtil.java        PNG/Markdown 导出
  Ui.java                柔和风 UI 工具
res/                     主题与图标
tools/fetch-android-jar.sh
```

## 许可证

[PolyForm Noncommercial 1.0.0](LICENSE) —— **禁止商用**的源码公开许可：

- ✅ 允许：个人学习、爱好项目、研究测试，以及慈善/教育/公共科研/政府等非商业组织使用、修改、分发
- ❌ 禁止：任何商业目的的使用（含商业产品集成、付费服务、公司内商用等）
- 版权持有人保留一切权利：可自行商用、闭源改版，或向他人单独出售商业授权（双重许可）
- 商业授权联系：见仓库 Issues
