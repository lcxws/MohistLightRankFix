package com.mohistmc.rankplugin;

import com.mohistmc.rankplugin.api.RankInfo;
import com.mohistmc.rankplugin.api.event.PlayerRankChangeEvent;
import com.mohistmc.rankplugin.api.event.RankRegisteredEvent;
import com.mohistmc.rankplugin.api.event.RankUnregisteredEvent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * RankPlugin 核心逻辑：rank 定义、玩家数据、计分板 Team 与特效。
 * 所有公开方法线程安全，供 Main（命令/事件）与 RankAPI 共用。
 */
public class RankManager {

    private final JavaPlugin plugin;
    /** 保护 rankDefs / playerRanks / rankConfig 的锁 */
    private final Object lock = new Object();
    private final AtomicBoolean saveQueued = new AtomicBoolean(false);

    private File rankFile;
    private YamlConfiguration rankConfig;
    private final Map<String, String> playerRanks = new HashMap<>();
    private final Map<String, RankInfo> rankDefs = new LinkedHashMap<>();
    private int effectTaskId = -1;

    private static final ChatColor[] RAINBOW = {
        ChatColor.RED, ChatColor.GOLD, ChatColor.YELLOW, ChatColor.GREEN,
        ChatColor.AQUA, ChatColor.BLUE, ChatColor.LIGHT_PURPLE
    };

    public RankManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /* ============================================================
     *  加载 / 保存
     * ============================================================ */

    public void load() {
        rankFile = new File(plugin.getDataFolder(), "rank.yml");
        if (!rankFile.exists()) plugin.saveResource("rank.yml", false);

        YamlConfiguration cfg = new YamlConfiguration();
        cfg.options().parseComments(true);
        try {
            cfg.load(rankFile);
        } catch (Exception ex) {
            plugin.getLogger().severe("rank.yml 加载失败: " + ex.getMessage());
            cfg = new YamlConfiguration();
        }
        rankConfig = cfg;

        synchronized (lock) {
            rankDefs.clear();
            playerRanks.clear();
            ConfigurationSection rs = rankConfig.getConfigurationSection("ranks");
            if (rs != null) {
                for (String key : rs.getKeys(false)) {
                    ConfigurationSection s = rs.getConfigurationSection(key);
                    if (s == null) continue;
                    rankDefs.put(key, new RankInfo(
                        s.getString("prefix", ""),
                        s.getString("suffix", ""),
                        s.getString("chat", "&7"),
                        s.getBoolean("rainbow", false),
                        s.getBoolean("blink", false),
                        s.getString("blinkColor", "&f")
                    ));
                }
            }
            ConfigurationSection ps = rankConfig.getConfigurationSection("players");
            if (ps != null) {
                for (String k : ps.getKeys(false)) playerRanks.put(k, ps.getString(k));
            }
        }
    }

    /** 立即写盘。所有写盘都走这里，天然串行。 */
    public void saveNow() {
        YamlConfiguration cfg;
        synchronized (lock) {
            cfg = rankConfig;
            List<String> ranksComments = cfg.getComments("ranks");
            List<String> playersComments = cfg.getComments("players");

            cfg.set("ranks", null);
            for (Map.Entry<String, RankInfo> e : rankDefs.entrySet()) {
                String base = "ranks." + e.getKey();
                RankInfo d = e.getValue();
                cfg.set(base + ".prefix", d.prefix);
                cfg.set(base + ".suffix", d.suffix);
                cfg.set(base + ".chat", d.chat);
                cfg.set(base + ".rainbow", d.rainbow);
                cfg.set(base + ".blink", d.blink);
                cfg.set(base + ".blinkColor", d.blinkColor);
            }
            cfg.setComments("ranks", ranksComments);

            cfg.set("players", null);
            for (Map.Entry<String, String> e : playerRanks.entrySet()) {
                cfg.set("players." + e.getKey(), e.getValue());
            }
            cfg.setComments("players", playersComments);
        }
        try {
            cfg.save(rankFile);
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    /**
     * 保存（可在任意线程调用）。
     * 主线程直接写盘；异步线程投递到主线程，多次调用合并为一次。
     */
    public void save() {
        if (Bukkit.isPrimaryThread()) {
            saveNow();
            return;
        }
        if (!saveQueued.compareAndSet(false, true)) return;
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                saveQueued.set(false);
                saveNow();
            });
        } catch (Exception ex) {
            // 插件正在关闭，调度器已不可用，直接写盘
            saveQueued.set(false);
            saveNow();
        }
    }

    /* ============================================================
     *  Rank 定义 API（供 RankAPI 与命令共用）
     * ============================================================ */

    public boolean hasRank(String name) {
        if (name == null) return false;
        synchronized (lock) { return rankDefs.containsKey(name); }
    }

    public RankInfo getRankInfo(String name) {
        if (name == null) return null;
        synchronized (lock) { return rankDefs.get(name); }
    }

    public List<String> getRankNames() {
        synchronized (lock) { return new ArrayList<>(rankDefs.keySet()); }
    }

    /** 注册/覆盖 rank 定义。触发 RankRegisteredEvent（可取消）。 */
    public boolean registerRank(String name, RankInfo info) {
        if (name == null || name.trim().isEmpty() || info == null) return false;
        name = name.trim();

        boolean overwrite;
        synchronized (lock) { overwrite = rankDefs.containsKey(name); }

        RankRegisteredEvent ev = new RankRegisteredEvent(name, info, overwrite, !Bukkit.isPrimaryThread());
        Bukkit.getPluginManager().callEvent(ev);
        if (ev.isCancelled()) return false;

        synchronized (lock) { rankDefs.put(name, ev.getRankInfo()); }
        save();

        // 覆盖注册：挂着该 rank 的在线玩家立刻换新样式
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (name.equals(getRankOf(p.getName()))) applyIfOnline(p.getName());
        }
        return true;
    }

    /** 注销 rank 定义。触发 RankUnregisteredEvent（可取消）。持有者数据保留。 */
    public boolean unregisterRank(String name) {
        if (name == null) return false;
        RankInfo removed;
        synchronized (lock) { removed = rankDefs.remove(name); }
        if (removed == null) return false;

        RankUnregisteredEvent ev = new RankUnregisteredEvent(name, removed, !Bukkit.isPrimaryThread());
        Bukkit.getPluginManager().callEvent(ev);
        if (ev.isCancelled()) {
            synchronized (lock) { rankDefs.put(name, removed); }
            return false;
        }
        save();

        // 挂着该 rank 的在线玩家立刻清掉视觉
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (name.equals(getRankOf(p.getName()))) applyIfOnline(p.getName());
        }
        return true;
    }

    /* ============================================================
     *  玩家 rank API
     * ============================================================ */

    public String getRankOf(String playerName) {
        if (playerName == null) return null;
        synchronized (lock) { return playerRanks.get(playerName); }
    }

    public Map<String, String> getAllPlayerRanks() {
        synchronized (lock) { return new HashMap<>(playerRanks); }
    }

    public List<String> getPlayersWithRank(String rankName) {
        synchronized (lock) {
            List<String> out = new ArrayList<>();
            for (Map.Entry<String, String> e : playerRanks.entrySet()) {
                if (e.getValue() != null && e.getValue().equals(rankName)) out.add(e.getKey());
            }
            return out;
        }
    }

    /** 给予 rank（在线/离线均可）。触发 PlayerRankChangeEvent（可取消）。 */
    public boolean giveRank(String playerName, String rankName) {
        if (playerName == null || playerName.trim().isEmpty() || rankName == null) return false;
        playerName = playerName.trim();
        rankName = rankName.trim();

        if (!hasRank(rankName)) return false;
        String old = getRankOf(playerName);
        if (rankName.equals(old)) return true; // 幂等

        PlayerRankChangeEvent ev = new PlayerRankChangeEvent(playerName, old, rankName, !Bukkit.isPrimaryThread());
        Bukkit.getPluginManager().callEvent(ev);
        if (ev.isCancelled()) return false;

        synchronized (lock) { playerRanks.put(playerName, rankName); }
        applyIfOnline(playerName);
        save();
        return true;
    }

    /** 移除 rank。触发 PlayerRankChangeEvent（newRank=null，可取消）。 */
    public boolean removeRank(String playerName) {
        if (playerName == null || playerName.trim().isEmpty()) return false;
        playerName = playerName.trim();

        String old;
        synchronized (lock) { old = playerRanks.remove(playerName); }
        if (old == null) return true; // 本来就没有，幂等成功

        PlayerRankChangeEvent ev = new PlayerRankChangeEvent(playerName, old, null, !Bukkit.isPrimaryThread());
        Bukkit.getPluginManager().callEvent(ev);
        if (ev.isCancelled()) {
            synchronized (lock) { playerRanks.put(playerName, old); }
            return false;
        }
        applyIfOnline(playerName);
        save();
        return true;
    }

    /* ============================================================
     *  Team 管理 — 主计分板 + 同步到所有玩家的私有计分板
     *  这样 EconomyPlugin 等使用私有计分板的插件也能正常显示 rank
     * ============================================================ */

    /**
     * 创建/更新主计分板上的 rank Team，并同步到所有在线玩家的私有计分板
     */
    private Team createOrUpdateTeam(String teamName, String prefix, String suffix, ChatColor color) {
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = main.getTeam(teamName);
        if (team == null) {
            team = main.registerNewTeam(teamName);
        }
        team.setPrefix(prefix);
        team.setSuffix(suffix);
        if (color != null) team.setColor(color);
        if (!team.hasEntry(teamName.substring(2))) {
            team.addEntry(teamName.substring(2));
        }

        // ★ 同步到所有在线玩家的私有计分板
        syncToAllPrivate(team);
        return team;
    }

    /**
     * 把主计分板上的 Team 状态同步到所有玩家的私有计分板
     */
    private void syncToAllPrivate(Team source) {
        String name = source.getName();
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Scoreboard sb = p.getScoreboard();
            if (sb == null || sb == main) continue;
            Team dest = sb.getTeam(name);
            if (dest == null) {
                try { dest = sb.registerNewTeam(name); } catch (Exception ex) { continue; }
            }
            dest.setPrefix(source.getPrefix());
            dest.setSuffix(source.getSuffix());
            dest.setColor(source.getColor());
            dest.setAllowFriendlyFire(source.allowFriendlyFire());
            dest.setCanSeeFriendlyInvisibles(source.canSeeFriendlyInvisibles());
            for (String entry : source.getEntries()) {
                if (!dest.hasEntry(entry)) dest.addEntry(entry);
            }
        }
    }

    /* ============================================================
     *  特效 & Apply
     * ============================================================ */

    public void startEffectTask() {
        int[] tick = {0};
        effectTaskId = Bukkit.getScheduler().scheduleSyncRepeatingTask(plugin, () -> {
            int phase = ++tick[0];
            Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
            for (Player p : Bukkit.getOnlinePlayers()) {
                RankInfo def;
                synchronized (lock) {
                    def = rankDefs.get(playerRanks.get(p.getName()));
                }
                if (def == null || (!def.rainbow && !def.blink)) continue;
                Team t = main.getTeam("r-" + p.getName());
                if (t == null) continue;

                String prefix = ChatColor.translateAlternateColorCodes('&', def.prefix);
                String suffix = ChatColor.translateAlternateColorCodes('&', def.suffix);

                if (def.rainbow) {
                    ChatColor c = RAINBOW[(phase / 2) % 7];
                    t.setPrefix(c + prefix);
                    t.setSuffix(c + suffix);
                    t.setColor(c);
                } else if (def.blink) {
                    ChatColor cc = parseColor((phase % 6) < 3 ? def.suffix : def.blinkColor);
                    if (cc == null) cc = ChatColor.WHITE;
                    t.setPrefix(cc + prefix);
                    t.setSuffix(cc + suffix);
                    t.setColor(cc);
                }
                // ★ 特效更新后同步到所有私有计分板
                syncToAllPrivate(t);
            }
        }, 0L, 2L);
    }

    public void stopEffectTask() {
        if (effectTaskId != -1) {
            Bukkit.getScheduler().cancelTask(effectTaskId);
            effectTaskId = -1;
        }
    }

    public void cleanupTeams() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team t : new ArrayList<>(board.getTeams())) {
            if (t.getName().startsWith("r-")) t.unregister();
        }
    }

    /** 重载配置并刷新所有在线玩家（自动切主线程） */
    public void reload() {
        if (!Bukkit.isPrimaryThread()) {
            try { Bukkit.getScheduler().runTask(plugin, this::reload); } catch (Exception ignored) {}
            return;
        }
        stopEffectTask();
        load();
        cleanupTeams();
        for (Player p : Bukkit.getOnlinePlayers()) applyRank(p);
        startEffectTask();
    }

    /**
     * 应用玩家的 rank 视觉（必须在主线程，异步调用会自动调度）。
     * def 为 null 时清理旧 Team 并还原 Tab 名称。
     */
    public void applyRank(Player p) {
        if (!Bukkit.isPrimaryThread()) {
            try { Bukkit.getScheduler().runTask(plugin, () -> applyRank(p)); } catch (Exception ignored) {}
            return;
        }

        String rankName = getRankOf(p.getName());
        RankInfo def = getRankInfo(rankName);

        // 先清理旧 Team
        Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
        Team old = main.getTeam("r-" + p.getName());
        if (old != null) old.unregister();

        if (def == null) {
            p.setPlayerListName(p.getName());
            // ★ 确保私有计分板上也没有旧 team
            for (Player online : Bukkit.getOnlinePlayers()) {
                Scoreboard sb = online.getScoreboard();
                if (sb == null || sb == main) continue;
                Team t = sb.getTeam("r-" + p.getName());
                if (t != null) t.unregister();
            }
            return;
        }

        String prefix = ChatColor.translateAlternateColorCodes('&', def.prefix);
        String suffix = ChatColor.translateAlternateColorCodes('&', def.suffix);
        ChatColor color = null;
        if (!def.rainbow && !def.blink) {
            color = parseColor(def.suffix);
        }

        createOrUpdateTeam("r-" + p.getName(), prefix, suffix, color);
    }

    /** 玩家在线才应用（异步安全） */
    public void applyIfOnline(String playerName) {
        if (Bukkit.isPrimaryThread()) {
            Player p = Bukkit.getPlayerExact(playerName);
            if (p != null) applyRank(p);
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player p = Bukkit.getPlayerExact(playerName);
                if (p != null) applyRank(p);
            });
        } catch (Exception ignored) {}
    }

    private ChatColor parseColor(String s) {
        if (s == null || s.isEmpty()) return null;
        for (int i = 0; i < s.length() - 1; i++) {
            if (s.charAt(i) == '&') {
                ChatColor c = ChatColor.getByChar(s.charAt(i + 1));
                if (c != null && c.isColor()) return c;
            }
        }
        return null;
    }

    /** 插件关闭时调用：停任务 + 存盘 + 清 Team */
    public void shutdown() {
        stopEffectTask();
        saveNow();
        if (Bukkit.isPrimaryThread()) cleanupTeams();
    }
}
