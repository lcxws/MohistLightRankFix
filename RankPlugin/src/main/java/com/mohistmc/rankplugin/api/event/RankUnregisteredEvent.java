package com.mohistmc.rankplugin.api.event;

import com.mohistmc.rankplugin.api.RankInfo;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 注销一个 rank 定义时触发，可取消（取消则注销失败）。
 * 注意：持有该 rank 的玩家数据不会被清除，重新注册同名 rank 后自动恢复显示。
 * 若调用方在异步线程调用 API，则本事件也会以异步事件触发。
 */
public class RankUnregisteredEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String rankName;
    private final RankInfo rankInfo;
    private boolean cancelled;

    public RankUnregisteredEvent(String rankName, RankInfo rankInfo, boolean async) {
        super(async);
        this.rankName = rankName;
        this.rankInfo = rankInfo;
    }

    public String getRankName() { return rankName; }

    /** 被注销的 rank 定义 */
    public RankInfo getRankInfo() { return rankInfo; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
