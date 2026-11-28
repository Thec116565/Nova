package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;
import net.minecraft.util.StringUtils;

import java.util.Locale;

/**
 * Polyfrost Chatting-inspired chat enhancement suite:
 * clear background, compact duplicate stacking, 8x8 player Chat Heads,
 * Click-to-Copy (Ctrl+Click or Middle-Click), and Chat Filter Tabs.
 */
public class ChatTweaksModule extends Module {
    public enum ChatTab {
        ALL("T\u1ea5t C\u1ea3"),
        TEAM("\u0110\u1ed9i / Party"),
        PM("Tin Ri\u00eang"),
        SYS("H\u1ec7 Th\u1ed1ng");

        private final String label;

        ChatTab(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    public final Setting.BooleanSetting clearBackground = addSetting(
        new Setting.BooleanSetting("clear_bg", "X\u00f3a N\u1ec1n \u0110en Chat", "X\u00f3a khung n\u1ec1n t\u1ed1i ph\u00eda sau tin nh\u1eafn chat (v\u1eabn gi\u1eef thanh cu\u1ed9n)", true));
    public final Setting.BooleanSetting infiniteHistory = addSetting(
        new Setting.BooleanSetting("keep_history", "L\u01b0u 1.000 D\u00f2ng & Gi\u1eef Khi \u0110\u1ed5i S\u1ea3nh", "M\u1edf r\u1ed9ng l\u1ecbch s\u1eed chat t\u1eeb 100 l\u00ean 1.000 d\u00f2ng v\u00e0 kh\u00f4ng x\u00f3a khi \u0111\u1ed5i s\u1ea3nh", true));
    public final Setting.BooleanSetting compactChat = addSetting(
        new Setting.BooleanSetting("compact", "G\u1ed9p Tin Nh\u1eafn Tr\u00f9ng", "T\u1ef1 \u0111\u1ed9ng g\u1ed9p c\u00e1c d\u00f2ng chat l\u1eb7p l\u1ea1i gi\u1ed1ng nhau k\u00e8m [x2]", true));
    public final Setting.BooleanSetting showChatHeads = addSetting(
        new Setting.BooleanSetting("show_heads", "Avatar \u0110\u1ea7u Ng\u01b0\u1eddi Ch\u01a1i", "Hi\u1ec3n th\u1ecb \u0111\u1ea7u skin 8x8 2 l\u1edbp c\u1ea1nh tin nh\u1eafn ng\u01b0\u1eddi ch\u01a1i", true));
    public final Setting.BooleanSetting clickToCopy = addSetting(
        new Setting.BooleanSetting("copy_chat", "Ctrl+Click / Chu\u1ed9t Gi\u1eefa Copy", "Gi\u1eef Ctrl + Click tr\u00e1i ho\u1eb7c b\u1ea5m Chu\u1ed9t Gi\u1eefa v\u00e0o d\u00f2ng chat \u0111\u1ec3 copy", true));
    public final Setting.BooleanSetting chatTabs = addSetting(
        new Setting.BooleanSetting("chat_tabs", "Thanh L\u1ecdc Tab Chat", "Hi\u1ec7n b\u1ed9 l\u1ecdc T\u1ea5t C\u1ea3 / Party-Team / Tin Ri\u00eang / H\u1ec7 Th\u1ed1ng khi m\u1edf chat", true));
    public final Setting.BooleanSetting commandSuggest = addSetting(
        new Setting.BooleanSetting("command_suggest", "G\u1ee3i \u00dd L\u1ec7nh (Ki\u1ec3u 1.21)", "Hi\u1ec7n b\u1ea3ng g\u1ee3i \u00fd l\u1ec7nh & tham s\u1ed1 tr\u1ef1c ti\u1ebfp khi g\u00f5 / gi\u1ed1ng Minecraft 1.21+", true));

    private ChatTab activeTab = ChatTab.ALL;

    public ChatTweaksModule() {
        super(
            "chat_tweaks",
            "N\u00e2ng C\u1ea5p Khung Chat (Chatting)",
            "Avatar skin c\u1ea1nh chat, l\u1ecdc Tab Party/PM, Click copy tin nh\u1eafn, g\u1ed9p spam v\u00e0 x\u00f3a n\u1ec1n \u0111en.",
            Category.VISUAL,
            true
        );
    }

    public ChatTab getActiveTab() {
        return activeTab;
    }

    public void setActiveTab(ChatTab tab) {
        this.activeTab = tab != null ? tab : ChatTab.ALL;
    }

    public boolean matchesActiveTab(String formattedText) {
        if (activeTab == ChatTab.ALL || formattedText == null) return true;
        String clean = StringUtils.stripControlCodes(formattedText).trim();
        String low = clean.toLowerCase(Locale.ROOT);
        switch (activeTab) {
            case TEAM:
                return low.contains("party >")
                    || low.contains("guild >")
                    || low.contains("team >")
                    || low.contains("[party]")
                    || low.contains("[team]")
                    || low.contains("[guild]")
                    || low.contains("[clan]")
                    || low.contains("[\u0111\u1ed9i]")
                    || low.contains("[bang]");
            case PM:
                return low.startsWith("from ")
                    || low.startsWith("to ")
                    || low.contains(" -> ")
                    || low.contains(" <- ")
                    || low.contains("[pm]")
                    || low.contains("[msg]")
                    || low.contains("whispers")
                    || low.contains("nh\u1eafn ri\u00eang");
            case SYS:
                return ChatHeadHelper.resolveSenderSkin(formattedText) == null;
            default:
                return true;
        }
    }
}
