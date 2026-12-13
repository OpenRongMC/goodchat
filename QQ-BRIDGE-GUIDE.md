# GoodChat QQ 机器人群服互联完整教程

本文档面向服主，手把手说明如何从零部署 QQ 机器人后端，并安全接入 **GoodChat** 实现 Minecraft 与 QQ 群互联。

---

## 一、工作原理与方案选型

GoodChat 自身不直接登录 QQ 账号，而是通过标准协议对接 QQ 机器人后端：

```text
QQ 群 ◀──▶ 机器人后端 (NapCatQQ / Lagrange / LLOneBot) ◀── OneBot v11 WS/HTTP ──▶ GoodChat (MC服)
QQ 群 ───▶ QQ 开放平台官方 API v2 (仅接收) ────────────── WSS Gateway ───────────▶ GoodChat (MC服)
```

### 方案怎么选？

| 方案 | 双向收发 | 资源占用 | 部署难度 | 推荐人群 |
|------|----------|----------|----------|----------|
| **NapCatQQ**（最推荐） | ✅ 双向 | 中（约 150–300MB） | 简单（自带 WebUI） | 绝大多数服主，Docker / Windows 均可 |
| **Lagrange.Core** | ✅ 双向 | 极低（纯协议无头） | 中等（改 JSON 配置） | 低配 Linux VPS / 手机 Linux 容器 |
| **LLOneBot** | ✅ 双向 | 较高（需桌面 NTQQ） | 简单 | Windows 本地桌面挂机 |
| **QQ 官方开放平台 API** | ⚠️ 仅接收 | 无（直连腾讯网关） | 需注册开放平台 | 合规备用 / 仅接收 `@机器人` 指令 |

> **安全机制说明（GoodChat 内置）**：
> 1. **必须配置 16 位以上 `connection-key`**：同时作为 OneBot 鉴权密钥与防误操作口令。
> 2. **OneBot 强制验群**：连上后自动调用 `get_group_list`，确认机器人确实在配置的数字群内才会放行转发，并在控制台输出加密的 `api-token`。
> 3. **官方模式显式配对**：即使拿到 `api-token`，首次连接仍需管理员在目标群内 `@官方机器人` 发送控制台生成的 **8 位一次性随机配对码** 才会开始转发；修改映射后配对自动失效。
> 4. **连续失败自动停用**：重试达到上限后会自动停用并写入 `qq-bridge-state.yml`，防止无限刷错或被风控，修复后在**控制台**执行 `/gchat qq enable <connection-key>` 即可重新启用。

---

## 二、准备一个连接密钥（先做这一步）

先生成一个至少 16 位的随机字符串作为 `connection-key`（例如 `RongMC_2026_x9K7mP4qL2vN8wZ`）。
这个密钥会在**机器人后端**和 **GoodChat `config.yml`** 两边填写**完全一致**的值。

---

## 三、方案 A：NapCatQQ 部署与接入（最推荐）

### 1. 部署 NapCatQQ

#### 方式 1：Linux Docker（推荐，最省心）
```bash
docker run -d \
  --name napcat \
  --restart always \
  -e ACCOUNT=你的机器人QQ号 \
  -p 3001:3001 \
  -p 6099:6099 \
  -v /data/napcat/config:/app/napcat/config \
  -v /data/napcat/ntqq:/app/.config/QQ \
  mlikiowa/napcat-docker:latest
```
启动后查看日志获取登录二维码与 WebUI Token：
```bash
docker logs -f napcat
```
用手机 QQ 扫码登录机器人小号，然后浏览器打开 `http://<服务器IP>:6099/webui` 进入管理后台。

#### 方式 2：Windows 一键包
1. 前往 GitHub 搜索 `NapNeko/NapCatQQ`，下载最新的 Windows Shell/Framework 发布包解压。
2. 运行启动脚本，按提示扫码登录机器人小号，并打开控制台显示的 WebUI 地址。

> **防风控建议**：不要用刚注册的新号直接挂机；建议使用已实名、正常使用过一段时间的旧号/小号，并让机器人账号提前加入你要互联的 QQ 群。

---

### 2. 配置网络通信（二选一）

#### 情况 1：MC 服和 NapCatQQ 在同一台机器 → 用「正向 WebSocket」（最简单）

1. 打开 NapCatQQ WebUI → **网络配置** → **新建** → 选择 **WebSocket 服务器**：
   - **名称**：`goodchat-ws`
   - **Host**：`127.0.0.1`
   - **Port**：`3001`
   - **Token**：填入你的 `connection-key`
   - 勾选 **启用** 并保存。
2. （可选）如果需要发送失败兜底，可再新建一个 **HTTP 服务器**（`127.0.0.1:3000`，同样填 `connection-key`）。
3. 编辑 `plugins/GoodChat/config.yml` 中的 `qq-bridge` 段：

```yaml
qq-bridge:
  enabled: true
  connection-key: "RongMC_2026_x9K7mP4qL2vN8wZ"
  priority: [onebot]
  fallback: true
  max-retries: 3
  retry-seconds: 10
  onebot:
    transport: forward-ws
    websocket-url: "ws://127.0.0.1:3001"
    http-api-url: "" # 如开了 HTTP 服务器可填 "http://127.0.0.1:3000"
    outgoing-filter:
      mode: server # server=复用服务器违禁词；onebot=发群前再按下方 words 二次过滤
      action: block
      replacement: "***"
      words: []
  mappings:
    - id: main
      channel: global
      onebot-group-id: "123456789" # 改成你的真实数字群号
      official-group-openid: ""
      api-token: ""
```

#### 情况 2：MC 服和 NapCatQQ 不在同一台机器 / 机器人在家里电脑（NAT 内网）→ 用「反向 WebSocket」

让 NapCatQQ 主动连向公网/可访问的 MC 服，无需给机器人端做内网穿透：

1. 编辑 MC 服的 `plugins/GoodChat/config.yml`：
```yaml
qq-bridge:
  enabled: true
  connection-key: "RongMC_2026_x9K7mP4qL2vN8wZ"
  priority: [onebot]
  onebot:
    transport: reverse-ws
    reverse-ws:
      host: "0.0.0.0" # 务必在防火墙限制仅允许机器人所在 IP 或使用安全密钥
      port: 3002
      path: "/onebot/v11/ws"
  mappings:
    - id: main
      channel: global
      onebot-group-id: "123456789"
```
2. 重载 GoodChat（`/gchat reload`），控制台出现：
   `OneBot 反向 WebSocket 已监听 ws://0.0.0.0:3002/onebot/v11/ws`
3. 在 NapCatQQ WebUI → **网络配置** → **新建** → 选择 **WebSocket 客户端**：
   - **URL**：`ws://<你的MC服IP>:3002/onebot/v11/ws`
   - **Token**：填入相同的 `connection-key`
   - **重连间隔**：`5000`（毫秒）
   - 勾选 **启用** 并保存。

---

### 3. 验证连接成功

配置好并执行 `/gchat reload`（或重启服务器）后，查看 MC 控制台：
- 看到 `[GoodChat] 群 main OneBot 验证通过。API 模式 token: ...`
- 看到 `群服互联已连接: onebot`

此时：
- 在 MC `global` 频道说话 → QQ 群会收到 `[服务器ID] 玩家昵称: 消息内容`（自动去除 MiniMessage 颜色标签，`<show>` 转为 `[展示物品]`）。
- 在 QQ 群说话 → MC `global` 频道会收到 `[QQ][global] 群名片: 消息内容`（自动将 CQ 码转换为 `@某人`、`[图片]`、`[表情]`、`[回复]` 等可读文本）。

---

## 四、方案 B：Lagrange.Core 无头部署（适合低配 VPS / 手机容器）

如果你不想在 Linux 上跑 NTQQ 桌面环境，可以用纯协议的 **Lagrange.OneBot**：

1. 前往 GitHub 搜索 `LagrangeDev/Lagrange.Core`，下载对应架构（`linux-x64` 或 `linux-arm64`）的 `Lagrange.OneBot`。
2. 首次运行 `./Lagrange.OneBot`，扫码登录并自动生成 `appsettings.json`。
3. 编辑 `appsettings.json` 中的 `Implementations`：

**正向 WS 示例（同机）：**
```json
"Implementations": [
  {
    "Type": "ForwardWebSocket",
    "Host": "127.0.0.1",
    "Port": 3001,
    "HeartBeatInterval": 5000,
    "AccessToken": "RongMC_2026_x9K7mP4qL2vN8wZ"
  }
]
```

**反向 WS 示例（跨机）：**
```json
"Implementations": [
  {
    "Type": "ReverseWebSocket",
    "Host": "你的MC服IP",
    "Port": 3002,
    "Suffix": "/onebot/v11/ws",
    "ReconnectInterval": 5000,
    "HeartBeatInterval": 5000,
    "AccessToken": "RongMC_2026_x9K7mP4qL2vN8wZ"
  }
]
```
4. `GoodChat/config.yml` 的写法与上方 NapCatQQ 完全相同。

---

## 五、方案 C：QQ 官方开放平台 API v2（仅接收，合规备用）

当你想把官方机器人作为 `onebot` 掉线时的只读备用接收通道（`priority: [onebot, official]`）：

1. 在 [QQ 开放平台](https://q.qq.com/) 创建机器人，获取 `AppID` 与 `AppSecret`，并将机器人拉入目标 QQ 群，获取该群的 `group_openid`。
2. 先用 OneBot 成功连过一次，从 MC 控制台复制 GoodChat 签发的 `api-token`。
3. 在 `config.yml` 中补全：
```yaml
qq-bridge:
  enabled: true
  connection-key: "RongMC_2026_x9K7mP4qL2vN8wZ"
  priority: [onebot, official]
  official:
    app-id: "你的AppID"
    app-secret: "你的AppSecret"
    sandbox: false
    pairing-timeout-seconds: 300
  mappings:
    - id: main
      channel: global
      onebot-group-id: "123456789"
      official-group-openid: "开放平台群group_openid"
      api-token: "把刚才OneBot控制台打印的token粘到这里"
```
4. 切换到官方模式首次连接时，控制台会输出：
   `[GoodChat] 请管理员在 QQ 群 main 内 @官方机器人发送配对码 12345678；配对前不会转发该群消息。`
5. 在目标 QQ 群里发送 `@官方机器人 12345678`，配对完成后状态会持久化到 `qq-bridge-state.yml`，之后重启无需重新配对（除非你修改了映射或 token）。

---

## 六、多群多频道映射示例

你可以把不同的 QQ 群映射到不同的 GoodChat 频道（比如主群连 `global`，管理群连 `staff`）：

```yaml
  mappings:
    - id: main
      channel: global
      onebot-group-id: "111111111"
      official-group-openid: ""
      api-token: ""
    - id: staff_group
      channel: staff
      onebot-group-id: "222222222"
      official-group-openid: ""
      api-token: ""
```

---

## 七、日常运维与常见问题排查

### 常用指令与界面
- **查看状态**：控制台或管理员输入 `/gchat qq status`；或游戏内打开 `/gchat` Dialog 主界面，点击 **「QQ 群服互联」** 查看实时状态与待配对列表。
- **重载配置**：`/gchat reload`
- **解除自动停用**（仅控制台）：`/gchat qq enable <你的connection-key>`

### 常见报错排查

| 现象 / 报错 | 原因 | 解决方法 |
|-------------|------|----------|
| `connection-key 至少需要 16 字符` | 密钥太短或留空 | 在 `config.yml` 填 16 位以上随机密钥 |
| `OneBot 群成员身份验证超时` | 连上了但没收到 `get_group_list` 回复，或 Token 不一致 | 检查两边 `connection-key` 是否完全一致；确认机器人已登录完成 |
| `OneBot 账号尚未加入群 xxx` | 机器人小号不在配置的 `onebot-group-id` 群里 | 把机器人拉进群，确认群号无空格且加了双引号 |
| `HTTP 401 Unauthorized`（反向 WS） | 机器人端填的 AccessToken 与 `connection-key` 不一致 | 核对两边的 Token |
| `已自动停用: 重试达到上限` | 机器人离线或地址错误触发保护 | 先修好机器人网络，再在**控制台**执行 `/gchat qq enable <connection-key>` |
| 游戏里发消息 QQ 收不到 | 当前处于 `official` 模式（仅接收），或被 `outgoing-filter` 拦截 | 用 `/gchat qq status` 确认当前模式为 `onebot [已连接]` |
