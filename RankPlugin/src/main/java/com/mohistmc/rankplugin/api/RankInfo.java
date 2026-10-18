package com.mohistmc.rankplugin.api;

/**
 * 不可变的 rank 定义。
 * 所有字符串均为 & 颜色码原始值（存储格式），显示时由 RankPlugin 翻译。
 */
public class RankInfo {

    /** 头顶/Tab列表前缀 */
    public final String prefix;
    /** 头顶/Tab列表后缀 */
    public final String suffix;
    /** 聊天格式模板: %1$s=玩家名, %2$s=消息 */
    public final String chat;
    /** 是否彩虹特效 */
    public final boolean rainbow;
    /** 是否闪烁特效 */
    public final boolean blink;
    /** 闪烁颜色 */
    public final String blinkColor;

    public RankInfo(String prefix, String suffix, String chat) {
        this(prefix, suffix, chat, false, false, "&f");
    }

    public RankInfo(String prefix, String suffix, String chat, boolean rainbow, boolean blink, String blinkColor) {
        this.prefix = prefix == null ? "" : prefix;
        this.suffix = suffix == null ? "" : suffix;
        this.chat = chat == null || chat.isEmpty() ? "&7%1$s&7: &f%2$s" : chat;
        this.rainbow = rainbow;
        this.blink = blink;
        this.blinkColor = blinkColor == null ? "&f" : blinkColor;
    }

    public String getPrefix() { return prefix; }
    public String getSuffix() { return suffix; }
    public String getChat() { return chat; }
    public boolean isRainbow() { return rainbow; }
    public boolean isBlink() { return blink; }
    public String getBlinkColor() { return blinkColor; }

    @Override
    public String toString() {
        return "RankInfo{prefix='" + prefix + "', suffix='" + suffix + "', chat='" + chat
            + "', rainbow=" + rainbow + ", blink=" + blink + ", blinkColor='" + blinkColor + "'}";
    }
}
