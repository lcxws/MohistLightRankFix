package com.mohistmc.rankplugin;

import com.mohistmc.rankplugin.api.RankAPI;
import com.mohistmc.rankplugin.api.RankInfo;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public class Main extends JavaPlugin implements Listener, org.bukkit.command.CommandExecutor, org.bukkit.command.TabCompleter {

    private RankManager manager;

    @Override
    public void onEnable() {
        manager = new RankManager(this);
        manager.load();

        // 注册 API（其他插件通过 RankAPI 调用）
        RankAPI.init(this);

        for (Player p : Bukkit.getOnlinePlayers()) manager.applyRank(p);
        Bukkit.getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("rank")).setExecutor(this);
        Objects.requireNonNull(getCommand("rank")).setTabCompleter(this);
        manager.startEffectTask();
        getLogger().info("RankPlugin enabled! API: " + RankAPI.class.getName());
    }

    @Override
    public void onDisable() {
        // 先摘除 API 引用，其他插件 isAvailable() 会返回 false
        RankAPI.shutdown(this);
        if (manager != null) manager.shutdown();
    }

    /** 核心逻辑管理器（内部用；外部插件请使用 RankAPI） */
    public RankManager getRankManager() { return manager; }

    /* 兼容旧方法：历史代码可能直接调用插件实例 */
    public void applyRank(Player p) { if (manager != null) manager.applyRank(p); }
    public void savePlayerData() { if (manager != null) manager.save(); }

    /* ============================================================
     *  聊天显示 Rank（Mohist 兼容版）
     * ============================================================ */

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        RankInfo def = manager.getRankInfo(manager.getRankOf(p.getName()));
        if (def == null) return;

        // chat 字段作为完整格式模板，支持 %1$s=玩家名, %2$s=消息
        // 例: "&6[&eVIP&6] &r%1$s&7: &f%2$s"
        String chatFormat = ChatColor.translateAlternateColorCodes('&', def.chat);

        // 替换占位符
        String formatted = chatFormat
            .replace("%1$s", p.getDisplayName())
            .replace("%2$s", e.getMessage());

        // Mohist 兼容：取消原事件，手动广播完整格式消息
        e.setCancelled(true);
        Bukkit.broadcastMessage(formatted + ChatColor.RESET);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (e.getPlayer().isOnline()) manager.applyRank(e.getPlayer());
        }, 5L);
    }

    /* ============================================================
     *  命令
     * ============================================================ */

    @Override
    public boolean onCommand(org.bukkit.command.CommandSender s, org.bukkit.command.Command c, String l, String[] a) {
        if (!s.hasPermission("rankplugin.admin")) { s.sendMessage("§c你没有权限"); return true; }
        if (manager == null) return true;
        if (a.length == 0) {
            s.sendMessage("§6===== RankPlugin =====");
            s.sendMessage("§e/rank give <玩家> <rank名> §7- 设置rank");
            s.sendMessage("§e/rank remove <玩家> §7- 移除rank");
            s.sendMessage("§e/rank list §7- 查看所有rank");
            s.sendMessage("§e/rank reload §7- 重载配置");
            return true;
        }
        switch (a[0].toLowerCase()) {
            case "give": {
                if (a.length < 3) { s.sendMessage("§c用法: /rank give <玩家> <rank名>"); return true; }
                Player t = Bukkit.getPlayer(a[1]);
                if (t == null) { s.sendMessage("§c玩家不在线: " + a[1]); return true; }
                if (!manager.hasRank(a[2])) { s.sendMessage("§cRank不存在: " + a[2]); return true; }
                if (manager.giveRank(t.getName(), a[2])) {
                    s.sendMessage("§a已设置 " + t.getName() + " 为 " + a[2]);
                    t.sendMessage("§a你的rank已更新为 " + a[2]);
                } else {
                    s.sendMessage("§c设置失败（rank不存在或被其他插件取消）: " + a[2]);
                }
                return true;
            }
            case "remove": {
                if (a.length < 2) { s.sendMessage("§c用法: /rank remove <玩家>"); return true; }
                Player t = Bukkit.getPlayer(a[1]);
                if (t == null) { s.sendMessage("§c玩家不在线: " + a[1]); return true; }
                if (manager.removeRank(t.getName())) {
                    s.sendMessage("§a已移除 " + t.getName() + " 的rank");
                    t.sendMessage("§a你的rank已被移除");
                } else {
                    s.sendMessage("§c移除失败（被其他插件取消）");
                }
                return true;
            }
            case "list": {
                s.sendMessage("§6===== Rank列表 =====");
                manager.getRankNames().forEach(name -> {
                    RankInfo d = manager.getRankInfo(name);
                    if (d == null) return;
                    String p = ChatColor.translateAlternateColorCodes('&', d.prefix + "玩家名" + d.suffix);
                    s.sendMessage(" §e" + name + " §7- " + p);
                });
                return true;
            }
            case "reload": {
                manager.reload();
                s.sendMessage("§a配置已重载");
                return true;
            }
            default: s.sendMessage("§c未知子命令");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(org.bukkit.command.CommandSender s, org.bukkit.command.Command c, String l, String[] a) {
        if (!s.hasPermission("rankplugin.admin") || manager == null) return Collections.emptyList();
        if (a.length == 1) return Arrays.asList("give", "remove", "list", "reload").stream()
            .filter(x -> x.startsWith(a[0].toLowerCase())).collect(Collectors.toList());
        if (a.length == 2 && (a[0].equalsIgnoreCase("give") || a[0].equalsIgnoreCase("remove")))
            return Bukkit.getOnlinePlayers().stream().map(Player::getName)
                .filter(x -> x.toLowerCase().startsWith(a[1].toLowerCase())).collect(Collectors.toList());
        if (a.length == 3 && a[0].equalsIgnoreCase("give"))
            return manager.getRankNames().stream()
                .filter(x -> x.toLowerCase().startsWith(a[2].toLowerCase())).collect(Collectors.toList());
        return Collections.emptyList();
    }
}
