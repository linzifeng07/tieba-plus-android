<div align="center">

# Tieba Plus (Android)

**基于 [TiebaLite](https://github.com/HuanCheng65/TiebaLite)（原作）/ [zzc10086/TiebaLite](https://github.com/zzc10086/TiebaLite)（上游维护分支）二次开发的第三方百度贴吧 Android 客户端**

[![Build Status](https://github.com/linzifeng07/tieba-plus-android/actions/workflows/build.yml/badge.svg?branch=4.0-dev)](https://github.com/linzifeng07/tieba-plus-android/actions/workflows/build.yml)
![Base](https://img.shields.io/badge/base-TiebaLite%204.0--dev-208AEF)
![Platform](https://img.shields.io/badge/Android-6.0%2B%20(API%2023)-3DDC84)
![License](https://img.shields.io/badge/License-GPLv3-blue.svg)
![Stack](https://img.shields.io/badge/Kotlin%20%C2%B7%20Jetpack%20Compose-7F52FF)

</div>

---

> **二次修改声明（GPL-3.0）**
> 本项目 Fork 自 [`zzc10086/TiebaLite`](https://github.com/zzc10086/TiebaLite)（`4.0-dev` 分支，该仓库源自原作者 [`HuanCheng65/TiebaLite`](https://github.com/HuanCheng65/TiebaLite)），在完整保留原项目提交历史、代码结构与 **GNU GPL-3.0** 开源协议的前提下，进行了功能扩展与缺陷修复（最近修改日期：2026-12-11）。
> 本项目为独立维护的二次修改版本，与原作者及上游维护者无官方隶属关系。如遇到本修改版相关问题请在本仓库提交 Issue，勿打扰原作者与上游维护者。

---

## 🚀 相比上游 TiebaLite 的新增与修复

- **全新 UI 视觉润色与首页双列防吞字优化（`v4.0.0-plus.5`）**：
  - **首页关注双列/多列卡片防吞字重构**：双列卡片吧名独占第一行全宽，彩色分级等级徽章与热度移至第二行，彻底避免手机双列下吧名被挤压截断；在 **设置 → 个性化 → 首页与布局** 新增「首页贴吧等级显示」（始终显示 / 双列时隐藏 / 始终隐藏）与「首页双列显示吧头像」开关，隐藏等级后支持吧名两行完整展示，已签到以头像角标/小绿勾无损提示
  - **全应用现代化视觉升级**：统一浅色/夜间/AMOLED/动态取色/透明主题自适应卡片表面与发丝描边、底部与侧边导航栏平滑胶囊选中指示器、现代化填充开关、信息流卡片排版与圆角细节、个人中心分组资料卡及设置页圆形图标徽章
- **平板 / 折叠屏大屏双栏与多列网格（对齐 iOS Tieba Plus `.10`）**：
  - **首页关注贴吧自动 2/3 列卡片网格**：宽屏画布自动按可用宽度以 2 列（`≥ 440dp`）/ 3 列（`≥ 660dp`）柔和圆角卡片网格展示，大字号自动降为单列，窄屏继续遵循单列设置
  - **动态页（推荐 / 关注 / 热榜）与贴吧页 IT 之家风格左右分栏**：大屏点击帖子自动展开左右分栏（左栏约 42% / `310–420dp` 保留列表与滚动进度，右栏展示完整帖子正文，顶部提供所属贴吧快捷胶囊、「全屏阅读 / 恢复分栏」与「关闭帖子」胶囊按钮，支持返回键与外接键盘 `ESC` 关闭）
  - **单双列一键切换**：动态页顶栏胶囊（`自动双列` / `点击单列`，分栏时左栏自动收敛为图标）、贴吧页顶栏按钮与 **设置 → 浏览习惯 → 大屏自动双列分栏** 三处实时同步
  - **防卡顿渲染优化**：左栏一步定宽零逐帧重测、右栏纯 GPU `graphicsLayer` 滑入/淡入动画、独立 `ViewModelStore` 切帖即时回收内存、`FeedCard` 与 `ThreadPage` 热路径缓存优化
- **首启强制手打免责声明**：
  - 首次打开应用需完整阅读「发帖、回复与私信免责声明」并在禁粘贴输入框中手动输入 `我已阅读并同意该免责声明` 后方可进入；在 **设置 → 关于**、发帖/回复工具栏及私信顶栏均提供随时查阅入口与发送前兜底校验
- **原生私信（IM）**：
  - 接入贴吧私信 WebSocket 协议（`ws://im.tieba.baidu.com:8000`），实现 CMD 1001 RSA+AES 握手、CMD 202003 增量同步、CMD 202006 实时推送、CMD 205001 发送文本/贴吧表情与图片、CMD 205006 上报已读回执
  - 支持在「消息 → 私信」查看会话、下拉同步、长按删除本地会话，以及从用户主页直接发起私信
- **消息中心升级（四栏与红点交互）**：
  - 消息中心扩展为四栏：**「回复我的」「提到我的」「赞我的」「私信」**，新增并适配「赞我的」（`/c/u/feed/agreeme`）列表解析与展示
  - 顶部四栏各自独立显示未读小红点，底栏 / 侧栏「消息」统一显示总未读计数角标
  - **双击底栏「消息」**：一键已读，立即清除全部四栏红点、列表红点、私信未读与角标
  - **双击顶部任意分类标签**：自动切换并循环滚动定位到带有红点的未读消息
- **修复用户拉黑与解除黑名单**：
  - 切换至官方 Protobuf `setUserBlack`（`cmd=309697`）接口，并保留旧版签名接口（`userMuteAdd` / `userMuteDel`）兜底，同时修复权限列表为空时的空指针问题
- **过滤动态与热榜直播内容**：
  - 在「关注动态」与「热榜」信息流中过滤含 `ala_info` 的直播贴
- **应用名与关于页致谢**：
  - 应用显示名更新为 **Tieba Plus**（当前版本 `4.0.0-plus.5`），关于页明确标注原作者项目、上游维护分支与 GPL-3.0 开源协议

---

## 📱 下载与构建

### 下载安装包

前往本仓库 [Releases](https://github.com/linzifeng07/tieba-plus-android/releases) 页面下载最新 APK。

> **安装提示**：本应用沿用上游包名 `com.huanchengfly.tieba.post`。若设备上已安装不同签名的原版 `贴吧 Lite` / `TiebaLite`，需先卸载旧包再安装本版本（注意提前备份本地配置）。

### 本地构建

环境要求：JDK 17、Android SDK（`compileSdk = 36`，`buildToolsVersion = 36.0.0`）。

```bash
./gradlew assembleRelease
```

生成的 APK 位于 `app/build/outputs/apk/release/`。如需使用自定义签名，可在项目根目录创建 `keystore.properties`（已被 `.gitignore` 忽略）：

```properties
keystore.file=your-release.jks
keystore.password=your_store_password
keystore.key.alias=your_key_alias
keystore.key.password=your_key_password
```

---

## 🔗 相关项目

- **iOS 版**：[linzifeng07/tieba-plus](https://github.com/linzifeng07/tieba-plus)（基于 [toamdou/TiebaLite-IOS](https://github.com/toamdou/TiebaLite-IOS) 二次开发）

---

## 🙏 致谢（原作者与上游项目）

本项目的全部基础架构与绝大多数核心功能均归功于原作者及上游社区贡献者，特此致谢：

- **[HuanCheng65/TiebaLite](https://github.com/HuanCheng65/TiebaLite)** — **贴吧 Lite 原作者与原始开源项目**
- **[zzc10086/TiebaLite](https://github.com/zzc10086/TiebaLite)** — **直接上游维护分支**（本项目 Fork 来源，持续维护 4.0-dev 版本）
- **[Starry-OvO/aiotieba](https://github.com/Starry-OvO/aiotieba)** — Asynchronous I/O Client for Baidu Tieba（协议与私信/拉黑接口参考）
- **[n0099/tbclient.protobuf](https://github.com/n0099/tbclient.protobuf)** — 百度贴吧客户端 Protocol Buffers 定义合集
- 以及所有为 `TiebaLite` 贡献过代码、翻译与反馈的开源社区成员

---

## 📄 许可证

本项目严格沿用原作者的 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 协议开源。

## ⚠️ 免责声明

1. **第三方客户端与风控风险**：本软件及源码**仅供学习交流使用，严禁用于商业用途**。本项目与百度官方无关，发帖、回复（含楼中楼）及私信等功能均基于公开社区协议实现。使用第三方客户端进行高频发帖、回复、私信或在异常网络/账号环境下操作，可能触发百度贴吧官方安全风控，存在弹出验证码、吞贴、功能受限、禁言乃至账号封禁等风险。
2. **内容合规与自担责任**：请严格遵守国家法律法规及百度贴吧社区规范，使用本项目产生的一切内容合规责任、账号异常、数据丢失及直接或间接后果均由使用者本人独立承担；首次打开应用需完整阅读并手动输入 `我已阅读并同意该免责声明` 后方可继续使用。
3. **版权归属**：百度贴吧相关 API 与数据版权归百度及原内容创作者所有。如对账号安全有顾虑，请直接使用百度贴吧官方客户端操作。
