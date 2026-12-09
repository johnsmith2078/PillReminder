# 按时吃药（PillReminder）

一个轻量级 Android 定时吃药打卡与漏服提醒 App，内置 GitHub Actions 云端自动编译配置，无需在本地安装 Android Studio 即可生成可安装的 `.apk`。

## 主要功能

- **定时吃药计划**：支持添加/编辑/删除多种药品，设置名称、剂量备注、每日服药时间和开关状态。
- **每日一键打卡**：首页展示今日服药进度与时间轴，点击即可记录精确服药时间，也支持撤销误操作。
- **忘记吃药自动弹出提醒**：
  - 到点发送高优先级系统通知（支持在通知栏直接点「立即打卡」）。
  - 若超过设定的宽限时间（默认 15 分钟，可在 5/10/15/30/60 分钟间选择）仍未打卡，会自动触发**漏服追催弹窗**（支持亮屏弹出、响铃震动），可选择「我已吃药」或「10分钟后再提醒」。
  - 提前打卡会自动取消后续追催闹钟；手机重启后自动恢复所有定时任务。
- **打卡历史记录**：按日期倒序查看历史服药记录（含按时/补卡标记），数据本地离线保存。

## 使用 GitHub Actions 云端生成 APK（3 步）

1. 在 GitHub 新建一个仓库（Public 或 Private 均可）。
2. 将本压缩包解压后的**所有文件**（注意保留隐藏目录 `.github/workflows/build-apk.yml`）上传或 `git push` 到仓库的 `main` 分支：
   ```bash
   git init
   git branch -M main
   git add .
   git commit -m "Initial commit: PillReminder app"
   git remote add origin https://github.com/<你的用户名>/<你的仓库名>.git
   git push -u origin main
   ```
3. 打开仓库页面的 **Actions** 标签页，等待 `Build Android APK` 运行完成（约 1~3 分钟），在页面底部的 **Artifacts** 中下载 `PillReminder-debug-apk`，解压后即可得到 `app-debug.apk` 并安装到 Android 手机。

## 手机端安装后的建议设置

- 允许 **通知权限**（Android 13+ 启动时会自动弹出申请）。
- 允许 **闹钟和提醒（精确闹钟）权限**，以确保到点准时触发。
- 如使用国产定制系统（MIUI / HarmonyOS / ColorOS / OriginOS 等），建议在系统设置中将本应用设为「允许后台运行 / 自启动 / 锁屏显示」，避免系统杀后台影响漏服弹窗。
