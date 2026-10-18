# RankPlugin API 使用说明（v1.1.0）

RankPlugin 现在对外提供完整的 Java API。**其他插件可以在不重启服务器的情况下**：

- 动态注册 / 注销 rank 名称（自动持久化到 `rank.yml`，重启后依然存在）
- 给予 / 移除任意玩家的 rank（**支持离线玩家**，上线后自动生效）
- 监听 rank 变更事件

---

## 一、接入方式

### 1. 你的插件 `plugin.yml`

```yaml
name: YourPlugin
main: com.example.yourplugin.YourPlugin
version: 1.0
api-version: '1.20'
depend: [RankPlugin]        # 硬依赖（推荐）：保证 YourPlugin 在 RankPlugin 之后加载
# 或者用软依赖：
# softdepend: [RankPlugin]  # 调用前必须用 RankAPI.isAvailable() 判空
```

> 写了 `depend` 后，Bukkit 类加载器会把 `com.mohistmc.rankplugin.api.*` 的类
> 委托给 RankPlugin 的类加载器，直接 import 即可，无需反射。

### 2. 你的插件 `build.gradle`

```gradle
repositories {
    flatDir { dirs '../RankPlugin/build/libs' }   // 指向 RankPlugin 的构建产物
}
dependencies {
    compileOnly name: 'RankPlugin-1.1.0'          // 只在编译期需要，运行期由服务器提供
}
```

或者不引依赖、直接用反射调用 `RankAPI` 的静态方法也可以（不推荐）。

---

## 二、API 一览（`com.mohistmc.rankplugin.api.RankAPI`）

所有方法均为 **静态方法，线程安全**，可在任意线程调用（异步调用时内部自动切回主线程处理计分板）。

### 状态

| 方法 | 说明 |
|---|---|
| `boolean isAvailable()` | RankPlugin 是否已启用（配合 `softdepend` 使用） |

### Rank 定义管理

| 方法 | 说明 |
|---|---|
| `boolean registerRank(String name, String prefix, String suffix, String chat)` | 注册/覆盖 rank，立即生效并写入 rank.yml |
| `boolean registerRank(String name, String prefix, String suffix, String chat, boolean rainbow, boolean blink, String blinkColor)` | 同上，支持彩虹/闪烁特效 |
| `boolean registerRank(String name, RankInfo info)` | 同上，用 RankInfo 对象 |
| `boolean unregisterRank(String name)` | 注销 rank（持有者的数据保留，重新注册后自动恢复显示） |
| `boolean hasRank(String name)` | rank 是否存在 |
| `RankInfo getRankInfo(String name)` | 获取 rank 定义，不存在返回 null |
| `List<String> getRankNames()` | 所有 rank 名（按注册顺序） |

`RankInfo` 字段：`prefix`、`suffix`、`chat`（聊天模板，`%1$s`=玩家名，`%2$s`=消息）、`rainbow`、`blink`、`blinkColor`。颜色码一律用 `&` 格式。

### 玩家 rank

| 方法 | 说明 |
|---|---|
| `boolean giveRank(String playerName, String rankName)` | 给予 rank，**离线玩家也可以**，上线自动生效 |
| `boolean giveRank(UUID uuid, String rankName)` | 按 UUID 给予（离线玩家需服务端能解析出名字） |
| `boolean removeRank(String playerName)` | 移除 rank |
| `String getRankOf(String playerName)` | 查询玩家当前 rank 名，没有返回 null |
| `Map<String, String> getAllPlayerRanks()` | 全部 玩家名→rank 快照 |
| `List<String> getPlayersWithRank(String rankName)` | 持有某 rank 的所有玩家（含离线） |

### 其它

| 方法 | 说明 |
|---|---|
| `void applyTo(Player p)` | 强制刷新某在线玩家的计分板 Team / Tab 显示 |
| `void reload()` | 等效 `/rank reload` |
| `void save()` | 立即持久化到 rank.yml |

**返回值约定**：操作成功返回 `true`；rank 不存在 / 参数非法 / 被事件取消 / API 不可用返回 `false`。

---

## 三、事件（`com.mohistmc.rankplugin.api.event`）

| 事件 | 触发时机 | 可取消 |
|---|---|---|
| `PlayerRankChangeEvent` | 玩家 rank 给予/替换/移除（`getNewRank()` 为 null 表示移除） | ✅ |
| `RankRegisteredEvent` | 注册/覆盖 rank 定义 | ✅ |
| `RankUnregisteredEvent` | 注销 rank 定义 | ✅ |

事件在数据落盘和视觉效果更新**之前**触发；如果 API 是从异步线程调用的，事件也会以异步事件触发（`event.isAsynchronous()` 为 true），处理时注意。

---

## 四、完整示例

```java
package com.example.yourplugin;

import com.mohistmc.rankplugin.api.RankAPI;
import com.mohistmc.rankplugin.api.RankInfo;
import com.mohistmc.rankplugin.api.event.PlayerRankChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public class YourPlugin extends JavaPlugin implements Listener {

    @Override
    public void onEnable() {
        // 1. 注册一个新 rank（立即生效，持久化，无需重启）
        RankAPI.registerRank("活动冠军", "&6[&e🏆冠军&6]", " &e🏆",
                "&6[&e🏆冠军&6] &r%1$s&7: &f%2$s",
                false, false, "&f");

        // 带彩虹特效的 rank
        RankAPI.registerRank("彩虹侠", "&a[彩虹]", "",
                "&a[彩虹] &r%1$s&7: &f%2$s",
                true, false, "&f");

        // 2. 给在线玩家
        Player p = Bukkit.getPlayer("lcxws");
        if (p != null) RankAPI.giveRank(p.getName(), "活动冠军");

        // 3. 给离线玩家（上线自动生效）
        RankAPI.giveRank("某个老玩家", "活动冠军");

        // 4. 监听变更
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    @EventHandler
    public void onRankChange(PlayerRankChangeEvent e) {
        getLogger().info(e.getPlayerName() + ": "
                + e.getOldRank() + " -> " + e.getNewRank());
        // e.setCancelled(true) 可以拦截这次变更
    }
}
```

---

## 五、热加载说明

- **其他插件随时可用**：服务器运行期间任何时刻调用 API 都有效，新注册的 rank 立即出现在 `/rank list`，新给予的 rank 立即刷新头顶/Tab/聊天显示，并自动保存到 `rank.yml`。
- **用 `softdepend` 的插件**：可能在 RankPlugin 之前启用，调用前务必判空：
  ```java
  if (RankAPI.isAvailable()) { ... }
  ```
- **RankPlugin 自身重载**（如 PlugMan `/plugman reload RankPlugin`）：重载期间 `isAvailable()` 短暂返回 false，重载完成后 API 自动恢复，玩家数据与 rank 定义均已保存，不会丢失。
- **玩家数据以玩家名为键存储**（与原版一致），改名后需要重新给予。

## 六、版本 / 构建

- 版本：1.1.0（原 1.0 逻辑 100% 保留：命令、聊天格式、彩虹/闪烁特效、私有计分板同步均不变）
- 构建：`gradlew build`
- 产物：`build/libs/RankPlugin-1.1.0.jar`
