package com.mohistmc.rankplugin.api.event;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 玩家 rank 变更事件（给予 / 移除 / 替换 rank 时触发）。
 * 在数据落盘和计分板 Team 更新之前触发，可取消。
 * 若调用方在异步线程调用 API，则本事件也会以异步事件触发。
 */
public class PlayerRankChangeEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String playerName;
    private final String oldRank;
    private final String newRank;
    private boolean cancelled;

    /**
     * @param playerName 玩家名（数据以玩家名存储，离线玩家同样有效）
     * @param oldRank    之前的 rank 名，没有则为 null
     * @param newRank    新的 rank 名，移除则为 null
     * @param async      是否异步触发
     */
    public PlayerRankChangeEvent(String playerName, String oldRank, String newRank, boolean async) {
        super(async);
        this.playerName = playerName;
        this.oldRank = oldRank;
        this.newRank = newRank;
    }

    /** 玩家名（可能离线） */
    public String getPlayerName() { return playerName; }

    /** 在线玩家对象，离线时返回 null */
    public Player getPlayer() { return Bukkit.getPlayerExact(playerName); }

    /** 之前的 rank 名，没有则为 null */
    public String getOldRank() { return oldRank; }

    /** 新的 rank 名，移除则为 null */
    public String getNewRank() { return newRank; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
