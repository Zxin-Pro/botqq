# BotQQ

一个 **仿 QQ 界面** 的 QQ 官方机器人手机客户端（Android）。

用 QQ 开放平台的 **AppID + AppSecret** 直接登录机器人，像用 QQ 一样看好友私聊 / 群聊 / 频道私信、手动回复消息。

> 非腾讯官方产品。聊天界面为仿 QQ 风格，与腾讯公司无关。

## 功能

- 用 AppID + AppSecret 登录（自动换取 access_token，快过期自动刷新）
- WebSocket 网关（`wss://api.sgroup.qq.com/websocket`）接收事件，支持心跳 / 断线重连 / Resume
- 会话列表：好友（单聊）/ 群聊 / 频道私信，未读数、最后一条消息、时间
- 仿 QQ 聊天窗口：气泡、头像、时间分隔、发送按钮
- 被动回复（60 分钟内有效，自动带 `msg_id` + `msg_seq`）与主动消息（无 `msg_id`）
- 本地保存会话和消息（SharedPreferences + JSON）
- 前台服务保持连接，新消息通知（点击直达对应会话）
- 深色模式下也是浅色 QQ 风格（没有做深色主题）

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
