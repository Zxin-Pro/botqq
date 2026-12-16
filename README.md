# BotQQ

一个 **仿 QQ 界面** 的 QQ 官方机器人手机客户端（Android）。

用 QQ 开放平台的 **AppID + AppSecret** 直接登录机器人，像用 QQ 一样看好友私聊 / 群聊 / 频道私信、手动回复消息。

> 非腾讯官方产品。聊天界面为仿 QQ 风格，与腾讯公司无关。

## 功能

- 用 AppID + AppSecret 登录（自动换取 access_token，快过期自动刷新）
- **多账号**：可以添加多个机器人账号，在「我 → 账号管理」里一键切换 / 删除
- WebSocket 网关（`wss://api.sgroup.qq.com/websocket`）接收事件，支持心跳 / 断线重连 / Resume
- 会话列表：好友（单聊）/ 群聊 / 频道私信，未读数、最后一条消息、时间
- 仿 QQ 聊天窗口：气泡、头像、时间分隔、发送按钮
- **真实头像**：单聊/群聊消息事件里带发送者头像直接显示；机器人头像来自 `/users/@me`
- **群名称 / 群资料**：调用 `GET /v2/groups/{group_openid}/info` 取群名、简介、分类、标签、成员数（该接口需要白名单，拿不到时会保留「群聊 xxxx」）
- **群头像**：QQ 官方没有群头像接口，用群里发言成员的头像拼 2×2 群头像
- **用户资料**：`GET /v2/users/{user_openid}/info` 取昵称、头像、是否接收主动消息
- **消息免打扰 / 置顶聊天 / 删除会话 / 清空聊天记录**（长按会话或在聊天信息页里操作）
- 长按消息：复制 / 撤回（2 分钟内的消息）
- 聊天信息页：置顶、免打扰开关 + 用户/群资料
- 被动回复（60 分钟内有效，自动带 `msg_id` + `msg_seq`）与主动消息（无 `msg_id`）
- 本地保存会话和消息（SharedPreferences + JSON，每个账号独立存一份）
- 前台服务保持连接，新消息通知（点击直达对应会话；免打扰的会话不弹通知）
- **图片 / 文件等富媒体**：能收也能发。接收消息解析 `attachments`（图片直接预览、文件卡片显示，可点开）；发送支持选图片 / 选文件，≤5MB 的走 base64 直传，大文件走分片上传（upload_prepare → PUT → upload_part_finish → files），再 `msg_type=7` 发出
- **回车键发送**：输入框键盘的「发送/回车」键直接发消息
- **流畅度优化**：消息落盘改后台线程防抖写入、状态增量更新、聊天列表 keyed + 打字不再重绘整个列表；从 v1.4.0 开始 Release 直接用优化版 release 包（非 debuggable）
- **仿 QQ 输入栏**：左边语音按钮（录音→WAV 上传→语音消息），右边「+」号面板（图片 / 文件）
- **图片点开预览**：聊天里点图片在 App 内全屏查看（不再跳浏览器）；自己发的图片也有预览
- **@提及与表情**：`<@openid>` 换成群里昵称，`<faceType=...>` 等表情标签从正文去掉；GIF 表情包能动了（coil-gif）
- **头像修复**：QQ 返回的头像地址是 http（thirdqq.qlogo.cn），已允许明文流量加载；机器人自己的头像来自 `/users/@me`
- **群头像**：官方没有群头像接口，改用群名首字头像（不再用成员头像拼图）
- **旧版本迁移**：从 v1.0.0 升级会保留原来的登录和聊天记录

## 界面

![BotQQ 界面预览](docs/preview.jpg)

- 登录页 →「消息 / 联系人 / 我」三栏底部导航（仿 QQ）
- 「消息」：搜索框样式 + 会话列表
- 「联系人」：按 好友 / 群聊 / 频道私信 分组
- 「我」：机器人资料、连接状态、重新连接、退出登录
- 聊天页：白色/蓝色气泡、时间分隔条、底部输入框

## 构建

APK 由 GitHub Actions 构建（`.github/workflows/android.yml`），无需本地 SDK：

- push 到 `main`：跑单元测试 + 构建 debug APK，上传 artifact `botqq-debug-apk`
- 打 `v*` tag：额外创建 GitHub Release 并附上 APK

本地构建（需要 Android SDK + JDK 17）：

```bash
./gradlew testDebugUnitTest assembleDebug
```

## 使用

1. 在 [QQ 开放平台](https://q.qq.com/) 创建机器人，拿到 AppID / AppSecret
2. 安装 APK，打开 BotQQ，填入 AppID + AppSecret 登录
3. 对方给机器人发消息后，会话出现在「消息」里
4. 进入会话输入文字点「发送」即可（60 分钟内会自动作为被动回复发出）

## 说明与限制

- QQ 官方没有「好友列表」接口，好友 / 群聊只有收到过消息后才会出现
- 群聊默认只能收到 @ 机器人 的消息（开启「接收所有消息」后才有全量消息）
- 主动消息受 QQ 开放平台限制，没有权限会发送失败
- AppSecret 保存在手机本地（SharedPreferences），请注意设备安全；
  如果泄露，到 QQ 开放平台重置 AppSecret
- 同一个机器人可以同时被多个客户端连接（AstrBot 可以继续挂着），
  但两边都会收到同一条消息，**手机端只建议人工回复**，不要再挂自动回复

## 技术栈

- Kotlin 2.0.21 / Jetpack Compose（Material 3）/ AGP 8.7.3 / Gradle 8.11.1
- OkHttp 4.12.0（WebSocket + HTTP）
- 包名：`io.github.zxinpro.botqq`

## License

MIT
