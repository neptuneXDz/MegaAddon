package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

public class FancyChat extends Module {
    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz";
    private static final String[] STYLES = {
        "𝑎𝑏𝑐𝑑𝑒𝑓𝑔ℎ𝑖𝑗𝑘𝑙𝑚𝑛𝑜𝑝𝑞𝑟𝑠𝑡𝑢𝑣𝑤𝑥𝑦𝑧",
        "𝐚𝐛𝐜𝐝𝐞𝐟𝐠𝐡𝐢𝐣𝐤𝐥𝐦𝐧𝐨𝐩𝐪𝐫𝐬𝐭𝐮𝐯𝐰𝐱𝐲𝐳",
        "𝔞𝔟𝔠𝔡𝔢𝔣𝔤𝔥𝔦𝔧𝔨𝔩𝔪𝔫𝔬𝔭𝔮𝔯𝔰𝔱𝔲𝔳𝔴𝔵𝔶𝔷",
        "𝙖𝙗𝙘𝙙𝙚𝙛𝙜𝙝𝙞𝙟𝙠𝙡𝙢𝙣𝙤𝙥𝙦𝙧𝙨𝙩𝙪𝙫𝙬𝙭𝙮𝙯",
        "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ",
        "𝕒𝕓𝕔𝕕𝕖𝕗𝕘𝕙𝕚𝕛𝕜𝕝𝕞𝕟𝕠𝕡𝕢𝕣𝕤𝕥𝕦𝕧𝕨𝕩𝕪𝕫",
        "𝓪𝓫𝓬𝓭𝑒𝓯𝑔𝓱𝓲𝓳𝓴𝓵𝓶𝓷𝓸𝓹𝓺𝓻𝓼𝓽𝓾𝓿𝔀𝔁𝔂𝔃"
    };

    private final Setting<Mode> mode = settings.getDefaultGroup().add(
        new EnumSetting.Builder<Mode>()
            .name("mode")
            .description("Select a chat style.")
            .defaultValue(Mode.Italic)
            .build()
    );

    public FancyChat() {
        super(AddonTemplate.CATEGORY, "fancy-chat", "Adds style to your outgoing messages.");
    }

    @EventHandler
    private void onMessage(SendMessageEvent event) {
        int[] mapped = STYLES[mode.get().ordinal()].codePoints().toArray();
        StringBuilder result = new StringBuilder(event.message.length());
        for (int offset = 0; offset < event.message.length();) {
            int cp = event.message.codePointAt(offset);
            offset += Character.charCount(cp);
            int lower = Character.toLowerCase(cp);
            int index = lower >= 'a' && lower <= 'z' ? lower - 'a' : -1;
            if (index >= 0 && mapped.length == 26) {
                int styled = mapped[index];
                if (Character.isUpperCase(cp)) {
                    // Mathematical alphabets have corresponding uppercase blocks for the common styles.
                    String upper = new String(Character.toChars(styled)).toUpperCase(java.util.Locale.ROOT);
                    result.append(upper);
                } else {
                    result.appendCodePoint(styled);
                }
            } else {
                result.appendCodePoint(cp);
            }
        }
        event.message = result.toString();
    }

    public enum Mode {
        Italic, Bold, RPG, Wurst, SmallCaps, Billboard, Cursive
    }
}
