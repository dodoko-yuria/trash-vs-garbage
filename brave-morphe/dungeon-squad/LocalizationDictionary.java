package app.trashvsgarbage.extension.dungeonsquad;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Immutable localization snapshot. Does not read files or touch game state. */
public final class LocalizationDictionary {
    private static final int COUNT = 4064;
    private static final String KEY_SHA = "7a59d182b0effced112d6ae71c3b8cc7e8040a60792b9021c32a3b6c16caf1f7";
    private static final String FORMAT_SHA = "4cf1e8b7f1e80d82a9b1553099425941976a6578d4a72c89f7c7f539d862060f";
    private static final Pattern TOKEN = Pattern.compile("\\{[^{}\\r\\n]+\\}|<[^<>\\r\\n]+>|%(?:\\d+\\$)?[sdif]|%%");
    private final Map<String, String> builtin;
    private final Map<String, String> entries;

    private LocalizationDictionary(Map<String, String> builtin, Map<String, String> entries) {
        this.builtin = builtin;
        this.entries = entries;
    }

    public static LocalizationDictionary create(Map<String, String> input) {
        Map<String, String> copy = new HashMap<>(input);
        if (copy.size() != COUNT) throw new IllegalArgumentException("Incomplete built-in dictionary");
        List<String> keys = new ArrayList<>(copy.keySet());
        Collections.sort(keys);
        StringBuilder names = new StringBuilder(), formats = new StringBuilder();
        for (String key : keys) {
            String value = copy.get(key);
            validateText(value);
            if (names.length() > 0) { names.append('\n'); formats.append('\n'); }
            names.append(key);
            formats.append(key).append('\t').append(signature(value));
        }
        if (!KEY_SHA.equals(sha(names.toString())) || !FORMAT_SHA.equals(sha(formats.toString())))
            throw new IllegalArgumentException("Built-in dictionary does not match Dungeon Squad 1.08.12");
        Map<String, String> immutable = Collections.unmodifiableMap(copy);
        return new LocalizationDictionary(immutable, immutable);
    }

    public LocalizationDictionary withOverrides(Map<String, String> overrides) {
        Map<String, String> merged = new HashMap<>(builtin);
        for (Map.Entry<String, String> entry : overrides.entrySet()) {
            String original = builtin.get(entry.getKey());
            String value = entry.getValue();
            if (original == null) throw new IllegalArgumentException("Unknown localization key: " + entry.getKey());
            validateText(value);
            if (!signature(original).equals(signature(value)))
                throw new IllegalArgumentException("Format mismatch: " + entry.getKey());
            merged.put(entry.getKey(), value);
        }
        return new LocalizationDictionary(builtin, Collections.unmodifiableMap(merged));
    }

    Map<String, String> snapshot() { return entries; }

    /** Null explicitly means use the game's original result. */
    public String lookup(String category, String key) {
        if (category == null || key == null) return null;
        return entries.get(category + '/' + key);
    }

    private static void validateText(String value) {
        if (value == null || value.trim().isEmpty() || value.length() > 16384 || value.indexOf('\0') >= 0)
            throw new IllegalArgumentException("Invalid localization text");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isHighSurrogate(c)) {
                if (++i >= value.length() || !Character.isLowSurrogate(value.charAt(i)))
                    throw new IllegalArgumentException("Unpaired UTF-16 surrogate");
            } else if (Character.isLowSurrogate(c)) throw new IllegalArgumentException("Unpaired UTF-16 surrogate");
        }
    }

    private static int occurrences(String value, String part) {
        int count = 0, pos = 0;
        while ((pos = value.indexOf(part, pos)) >= 0) { count++; pos += part.length(); }
        return count;
    }

    private static String signature(String value) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(value);
        while (matcher.find()) tokens.add(matcher.group());
        Collections.sort(tokens);
        StringBuilder result = new StringBuilder();
        for (String token : tokens) {
            if (result.length() > 0) result.append(' ');
            result.append(token);
        }
        return result.append('\t').append(occurrences(value, "\\n"))
            .append('\t').append(occurrences(value, "\n"))
            .append('\t').append(occurrences(value, "\t")).toString();
    }

    private static String sha(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder(64);
            for (byte b : digest) { out.append(Character.forDigit((b & 255) >>> 4, 16)); out.append(Character.forDigit(b & 15, 16)); }
            return out.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
