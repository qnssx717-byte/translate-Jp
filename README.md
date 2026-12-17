# MangaCN（第 1 版：导入管理 + 阅读器）

已实现：导入图片 / PDF / ZIP / CBZ、书架、阅读器（右到左翻页、双击/双指缩放、记忆进度）。
下一步：本地检测 + OCR + 翻译 → 气泡清除重绘 → 批量导出。

## 不装任何软件，直接云端出 APK
1. 在 github.com 新建一个仓库（私有也行），把本文件夹全部内容上传（保留 .github 文件夹）。
2. 打开仓库 Actions 页 → Build APK → Run workflow。
3. 约 5 分钟后，在该次运行底部 Artifacts 下载 MangaCN-debug-apk，解压得到 app-debug.apk。
4. 传到手机，允许「安装未知来源应用」后安装。

## 或用 Android Studio
打开本文件夹 → 等 Gradle 同步 → Build > Build APK。
