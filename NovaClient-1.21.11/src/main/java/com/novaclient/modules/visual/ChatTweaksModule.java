package com.novaclient.modules.visual;

import com.novaclient.core.Category;
import com.novaclient.core.Module;
import com.novaclient.core.Setting;

public class ChatTweaksModule extends Module {
    public final Setting.BooleanSetting compactChat = addSetting(
        new Setting.BooleanSetting("compact", "G\u1ed9p Tin Nh\u1eafn Tr\u00f9ng", "T\u1ef1 \u0111\u1ed9ng g\u1ed9p tin nh\u1eafn l\u1eb7p l\u1ea1i gi\u1ed1ng nhau k\u00e8m [x2]", true));

    public ChatTweaksModule() {
        super("chat_tweaks", "T\u1ed1i \u01afu Khung Chat", "G\u1ed9p tin nh\u1eafn l\u1eb7p l\u1ea1i ch\u1ed1ng spam m\u00e0n h\u00ecnh.", Category.VISUAL, true);
    }
}
