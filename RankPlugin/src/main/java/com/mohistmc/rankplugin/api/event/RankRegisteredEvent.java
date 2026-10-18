package com.mohistmc.rankplugin.api.event;

import com.mohistmc.rankplugin.api.RankInfo;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 注册 / 覆盖一个 rank 定义时触发，可取消（取消则注册失败）。
 * 若调用方在异步线程调用 API，则本事件也会以异步事件触发。
 */
public class RankRegisteredEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String rankName;
    private final RankInfo rankInfo;
    private final boolean overwrite;
    private boolean cancelled;

    public RankRegisteredEvent(String rankName, RankInfo rankInfo, boolean overwrite, boolean async) {
        super(async);
        this.rankName = rankName;
        this.rankInfo = rankInfo;
        this.overwrite = overwrite;
    }

    public String getRankName() { return rankName; }

    public RankInfo getRankInfo() { return rankInfo; }

    /** true = 覆盖已存在的同名 rank；false = 全新注册 */
    public boolean isOverwrite() { return overwrite; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
