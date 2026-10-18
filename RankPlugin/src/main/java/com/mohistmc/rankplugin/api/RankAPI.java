package com.mohistmc.rankplugin.api;

import com.mohistmc.rankplugin.Main;
import com.mohistmc.rankplugin.RankManager;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * RankPlugin 对外 API（静态门面）。
 *
 * <p>其他插件使用方式：
 * <pre>
 *   plugin.yml 中声明  depend: [RankPlugin]   （或 softdepend，配合 {@link #isAvailable()} 判空）
 *   构建时 compileOnly 依赖 RankPlugin 的 jar
 * </pre>
 *
 * <p>所有方法均线程安全：可从任意线程（包括异步线程）调用；
 * 涉及计分板的操作会自动调度到主线程执行，事件会以对应线程模式触发。
 *
 * <p>RankPlugin 自身被重载（如 PlugMan）时，{@link #isAvailable()} 会短暂返回 false，
 * 重载完成后恢复，无需重启服务器。
 */
public final class RankAPI {

    private static volatile Main plugin;

    private RankAPI() {}

    /* ==================== 内部（仅 RankPlugin 本体调用，勿用） ==================== */

    public static void init(Main instance) { plugin = instance; }

    public static void shutdown(Main instance) {
        if (plugin == instance) plugin = null;
    }

    private static RankManager mgr() {
        Main p = plugin;
        return p != null && p.isEnabled() ? p.getRankManager() : null;
    }

    /* ==================== 状态 ==================== */

    /** RankPlugin 是否已启用、API 可用 */
    public static boolean isAvailable() { return mgr() != null; }

    /* ==================== Rank 定义管理 ==================== */

    /**
     * 注册（或覆盖）一个 rank 定义，立即生效并持久化到 rank.yml。
     *
     * @param name   rank 名称（唯一键，区分大小写，不建议包含空格）
     * @param prefix 前缀（& 颜色码）
     * @param suffix 后缀（& 颜色码，同时作为名字颜色）
     * @param chat   聊天格式模板，%1$s=玩家名, %2$s=消息
     * @return true = 成功；false = 参数非法 / 被事件取消 / API 不可用
     */
    public static boolean registerRank(String name, String prefix, String suffix, String chat) {
        return registerRank(name, new RankInfo(prefix, suffix, chat));
    }

    /**
     * 注册（或覆盖）一个 rank 定义（含特效），立即生效并持久化到 rank.yml。
     *
     * @param name       rank 名称
     * @param prefix     前缀
     * @param suffix     后缀
     * @param chat       聊天格式模板，%1$s=玩家名, %2$s=消息
     * @param rainbow    彩虹特效
     * @param blink      闪烁特效
     * @param blinkColor 闪烁颜色（& 颜色码）
     * @return true = 成功
     */
    public static boolean registerRank(String name, String prefix, String suffix, String chat,
                                       boolean rainbow, boolean blink, String blinkColor) {
        return registerRank(name, new RankInfo(prefix, suffix, chat, rainbow, blink, blinkColor));
    }

    /**
     * 注册（或覆盖）一个 rank 定义，立即生效并持久化到 rank.yml。
     * 触发 {@link com.mohistmc.rankplugin.api.event.RankRegisteredEvent}（可取消）。
     *
     * @param name rank 名称
     * @param info rank 定义
     * @return true = 成功
     */
    public static boolean registerRank(String name, RankInfo info) {
        RankManager m = mgr();
        return m != null && m.registerRank(name, info);
    }

    /**
     * 注销一个 rank 定义（玩家持有的引用保留，重新注册同名后自动恢复显示）。
     * 触发 {@link com.mohistmc.rankplugin.api.event.RankUnregisteredEvent}（可取消）。
     *
     * @return true = 成功注销；false = 不存在 / 被事件取消 / API 不可用
     */
    public static boolean unregisterRank(String name) {
        RankManager m = mgr();
        return m != null && m.unregisterRank(name);
    }

    /** 是否存在同名 rank 定义 */
    public static boolean hasRank(String name) {
        RankManager m = mgr();
        return m != null && m.hasRank(name);
    }

    /** 获取 rank 定义，不存在返回 null */
    public static RankInfo getRankInfo(String name) {
        RankManager m = mgr();
        return m == null ? null : m.getRankInfo(name);
    }

    /** 所有已注册 rank 名（按注册顺序） */
    public static List<String> getRankNames() {
        RankManager m = mgr();
        return m == null ? java.util.Collections.emptyList() : m.getRankNames();
    }

    /* ==================== 玩家 rank ==================== */

    /**
     * 给予玩家 rank（在线/离线玩家均可，离线玩家上线后自动生效）。
     * 触发 {@link com.mohistmc.rankplugin.api.event.PlayerRankChangeEvent}（可取消）。
     * 给予相同 rank 时幂等返回 true。
     *
     * @param playerName 玩家名
     * @param rankName   rank 名（必须已注册）
     * @return true = 成功；false = rank 未注册 / 玩家名为空 / 被事件取消 / API 不可用
     */
    public static boolean giveRank(String playerName, String rankName) {
        RankManager m = mgr();
        return m != null && m.giveRank(playerName, rankName);
    }

    /**
     * 给予玩家 rank（按 UUID）。在线玩家直接解析；
     * 离线玩家尝试通过服务端缓存解析名字，无法解析时返回 false。
     */
    public static boolean giveRank(UUID uuid, String rankName) {
        RankManager m = mgr();
        if (m == null || uuid == null) return false;
        Player online = org.bukkit.Bukkit.getPlayer(uuid);
        if (online != null) return m.giveRank(online.getName(), rankName);
        OfflinePlayer off = org.bukkit.Bukkit.getOfflinePlayer(uuid);
        String name = off == null ? null : off.getName();
        return name != null && m.giveRank(name, rankName);
    }

    /**
     * 移除玩家的 rank（在线/离线玩家均可）。
     * 触发 {@link com.mohistmc.rankplugin.api.event.PlayerRankChangeEvent}（newRank 为 null，可取消）。
     *
     * @return true = 成功（包括原本就没有 rank）；false = 被事件取消 / API 不可用
     */
    public static boolean removeRank(String playerName) {
        RankManager m = mgr();
        return m != null && m.removeRank(playerName);
    }

    /** 获取玩家当前 rank 名，没有则返回 null */
    public static String getRankOf(String playerName) {
        RankManager m = mgr();
        return m == null ? null : m.getRankOf(playerName);
    }

    /** 所有 玩家名 -> rank名 的快照（副本，修改不影响插件） */
    public static Map<String, String> getAllPlayerRanks() {
        RankManager m = mgr();
        return m == null ? new HashMap<>() : m.getAllPlayerRanks();
    }

    /** 持有指定 rank 的所有玩家名（含离线） */
    public static List<String> getPlayersWithRank(String rankName) {
        RankManager m = mgr();
        return m == null ? java.util.Collections.emptyList() : m.getPlayersWithRank(rankName);
    }

    /* ==================== 其它 ==================== */

    /** 强制刷新某个在线玩家的 rank 视觉效果（计分板 Team / Tab列表） */
    public static void applyTo(Player player) {
        RankManager m = mgr();
        if (m != null && player != null) m.applyRank(player);
    }

    /** 重载 rank.yml 配置（等效 /rank reload），会重刷所有在线玩家 */
    public static void reload() {
        RankManager m = mgr();
        if (m != null) m.reload();
    }

    /** 立即把内存数据持久化到 rank.yml */
    public static void save() {
        RankManager m = mgr();
        if (m != null) m.save();
    }
}
