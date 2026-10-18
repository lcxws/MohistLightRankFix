# RankPlugin

一个为 **Mohist 核心**量身定制的轻量级 Rank 称号插件。
无需 Vault、无需 PlaceholderAPI，仅需一个 `rank.yml`，就能给朋友服/微型服加上称号、Tab 前缀和聊天格式。

## ✨ 特性

- **零依赖** —— 不依赖 Vault / PlaceholderAPI / 任何第三方插件
- **称号三合一** —— 同时作用于 **Tab 列表（前缀 + 后缀）** 与 **聊天内容**（格式完全自定义）
- **彩虹 / 闪烁特效** —— 前缀后缀动态变色，Tab、头顶名字与聊天同步动画
- **私有计分板兼容** —— 自动把 Team 同步到玩家的个人计分板，装了经济/计分板类插件也不会吞掉称号
- **对外 API（v1.1.0 新增）** —— 其他插件可动态注册/给予称号、监听变更事件，**支持离线玩家**，详见 [API说明.md](RankPlugin/API说明.md)
- **自动生成配置** —— 首次启动自动生成 `rank.yml` 模板
- **专为 Mohist 优化** —— 通过重建聊天消息，修复 Mohist 下玩家名显示为 `<user>` 的问题
- **轻量开源** —— 整个插件只有十几 KB，代码清晰，方便二次修改

## 📦 安装

1. 从 [Releases](https://github.com/lcxws/MohistLightRankFix/releases) 下载 `RankPlugin-1.1.0.jar`
2. 放入服务端 `plugins/` 文件夹
3. 重启服务端（`/reload` 不推荐）
4. 编辑自动生成的 `plugins/RankPlugin/rank.yml`
5. 执行 `/rank reload` 即时生效

环境要求：**Mohist 1.20.1**、Java 17。

## ⚙️ 配置文件 `rank.yml`

```yaml
# chat = 聊天格式: %1$s=玩家名, %2$s=消息
# prefix/suffix = Tab 列表与头顶名字的前缀/后缀
ranks:
  管理员:
    prefix: '&4[&c管理员&4]'
    suffix: '&4'
    chat: '&4[&c管理员&4] &r%1$s&7: &f%2$s'
    rainbow: false
    blink: false
    blinkColor: '&6'

  战神:                       # 彩虹特效示例
    prefix: '&c[&4⚔&c]'
    suffix: '&c'
    chat: '&c[&4⚔&c] &r%1$s&7: &f%2$s'
    rainbow: true
    blink: false
    blinkColor: '&f'

  普通:
    prefix: ''
    suffix: ''
    chat: '&7%1$s&7: &f%2$s'
    rainbow: false
    blink: false

# 玩家名 -> 称号名（/rank give、/rank remove 会自动维护并保存）
players: {}
```

| 字段 | 说明 |
|------|------|
| `prefix` / `suffix` | Tab 列表与头顶名字的前缀/后缀（支持 `&` 颜色码） |
| `chat` | 聊天格式模板，`%1$s` = 玩家名，`%2$s` = 消息 |
| `rainbow` | 彩虹特效：Tab/头顶名字颜色循环 |
| `blink` | 闪烁特效：在 `suffix` 颜色与 `blinkColor` 之间交替 |
| `players` | 玩家名 → 称号名；也可手动编辑后 `/rank reload` |

## 🎮 命令与权限

| 命令 | 说明 |
|------|------|
| `/rank give <玩家名> <称号名>` | 给该玩家设置称号（需在线） |
| `/rank remove <玩家名>` | 移除玩家的称号 |
| `/rank list` | 列出所有已定义的称号（带样式预览） |
| `/rank reload` | 重载 `rank.yml` |

权限节点：`rankplugin.admin`（默认 **OP**）。没装权限插件时 OP 直接可用；装了 LuckPerms 等可把该节点授给任意组。

## 🔌 对外 API（v1.1.0+）

其他插件可动态注册称号、给任意玩家（含离线）设置称号、监听可取消事件：

```java
// 动态注册 + 给予（无需重启，自动持久化）
RankAPI.registerRank("活动冠军", "&6[&e🏆冠军&6]", " &e🏆",
        "&6[&e🏆冠军&6] &r%1$s&7: &f%2$s");
RankAPI.giveRank("Steve", "活动冠军");   // 离线玩家上线后自动生效
```

事件：`PlayerRankChangeEvent` / `RankRegisteredEvent` / `RankUnregisteredEvent`（均可取消）。
完整接入方式、方法表与示例见 [API说明.md](RankPlugin/API说明.md)。

## ⚠️ 已知问题与限制

- **Forge 模组聊天监听失效**：插件在最高优先级取消 `AsyncPlayerChatEvent` 并重建聊天消息，依赖 Forge `ServerChatEvent` 的模组将收不到玩家聊天（这是修复 Mohist `<user>` 问题的必要代价）。
- **主要面向 Mohist 1.20.1**：在 Spigot/Paper 1.20+ 理论可用但未逐一测试；聊天重建可能影响聊天签名/举报功能。
- **玩家数据以玩家名存储**：与旧版一致，改名后需重新给予（API 同理）。

## 🔧 构建

```bash
./gradlew build
# 产物: build/libs/RankPlugin-1.1.0.jar
```

Mohist 开发包（`com.mohistmc:mohistdev:1.20.1`）由 Gradle 自动下载，无需手动放 jar。JDK 17。

## 📄 许可证

[MIT](LICENSE) © 2026 Lcxws

> 开发备注（作者原话）：核心逻辑由 AI 辅助生成，作者进行了调试、适配与集成，并在实际服务器中验证。

## 🙏 致谢

- [MohistMC](https://mohistmc.com/) 团队为混合端做出的努力
- 所有在 Mohist 环境下奋斗的服务器管理员
