package com.example.addon.util;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class UwUSource {
    private static final Map<String, String> WORDS = Map.of(
        "small", "smol",
        "cute", "kawaii~",
        "fluff", "floof",
        "love", "luv",
        "stupid", "baka",
        "what", "nani",
        "meow", "nya~"
    );

    private static final List<String> EMOJIS = List.of(
        " rawr x3", " OwO", " UwU", " >w<", " (≧˘◡˘)", " (•̀ᴗ•́)",
        " (˘ω˘)", " σωσ", " òωó", " (U ﹏ U)", " ʘwʘ", " :3",
        " XD", " nyaa~~", " mya", " >_<", " rawr", " ^^", " (^•ω•^)"
    );

    private UwUSource() {
    }

    public static String uwuify(String input, int stutterChance, int emojiChance) {
        if (input == null || input.isEmpty()) return input;

        String output = input;
        for (Map.Entry<String, String> entry : WORDS.entrySet()) {
            Pattern pattern = Pattern.compile("\\b" + Pattern.quote(entry.getKey()) + "\\b", Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(output);
            StringBuffer result = new StringBuffer();
            while (matcher.find()) {
                String replacement = entry.getValue();
                String original = matcher.group();
                if (original.equals(original.toUpperCase(Locale.ROOT))) {
                    replacement = replacement.toUpperCase(Locale.ROOT);
                } else if (Character.isUpperCase(original.charAt(0))) {
                    replacement = Character.toUpperCase(replacement.charAt(0)) + replacement.substring(1);
                }
                matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
            }
            matcher.appendTail(result);
            output = result.toString();
        }

        output = output.replace("na", "nya").replace("Na", "Nya")
            .replace("nA", "nyA").replace("NA", "NYA")
            .replace('l', 'w').replace('r', 'w')
            .replace('L', 'W').replace('R', 'W');

        StringBuilder stuttered = new StringBuilder();
        String[] tokens = output.split("(?<=\\s)|(?=\\s)", -1);
        for (String token : tokens) {
            if (!token.isBlank() && token.length() > 1 && chance(stutterChance)) {
                stuttered.append(token.charAt(0)).append('-');
            }
            stuttered.append(token);
        }
        output = stuttered.toString();

        if (chance(emojiChance) && !output.isBlank()) {
            String emoji = EMOJIS.get(ThreadLocalRandom.current().nextInt(EMOJIS.size()));
            int end = output.length();
            char last = output.charAt(end - 1);
            if (last == '.' || last == '!' || last == '?') {
                output = output.substring(0, end - 1) + emoji + last;
            } else {
                output += emoji;
            }
        }
        return output;
    }

    private static boolean chance(int percent) {
        return ThreadLocalRandom.current().nextInt(100) < percent;
    }
}
