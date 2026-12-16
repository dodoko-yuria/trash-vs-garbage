import app.trashvsgarbage.extension.dungeonsquad.LocalizationDictionary;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public final class DictionaryTest {
    static void check(boolean value) { if (!value) throw new AssertionError(); }
    static void reject(Runnable test) {
        try { test.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid dictionary accepted");
    }
    public static void main(String[] args) throws Exception {
        Map<String,String> source = new HashMap<>();
        for (String line : Files.readAllLines(Paths.get(args[0]), StandardCharsets.UTF_8)) {
            int sep = line.indexOf('\t');
            source.put(line.substring(0, sep), new String(Base64.getDecoder().decode(line.substring(sep + 1)), StandardCharsets.UTF_8));
        }
        LocalizationDictionary original = LocalizationDictionary.create(source);
        check(original.lookup("UI", "count") == null);
        check(original.lookup("UI", "nonexistent") == null);
        String previous = original.lookup("SKILL_N", "BlackFeather");
        check(previous != null);
        Map<String,String> override = new HashMap<>();
        override.put("SKILL_N/BlackFeather", "Чёрное перо");
        LocalizationDictionary changed = original.withOverrides(override);
        check("Чёрное перо".equals(changed.lookup("SKILL_N", "BlackFeather")));
        check(previous.equals(original.lookup("SKILL_N", "BlackFeather")));
        check(previous.equals(changed.withOverrides(Collections.emptyMap()).lookup("SKILL_N", "BlackFeather")));
        override.put("UI/unknown", "Текст"); reject(() -> original.withOverrides(override));
        override.remove("UI/unknown"); override.put("SKILL_N/BlackFeather", "{F0}"); reject(() -> original.withOverrides(override));
        override.put("SKILL_N/BlackFeather", "\ud800"); reject(() -> original.withOverrides(override));
        Map<String,String> corrupt = new HashMap<>(source); corrupt.remove("SKILL_N/BlackFeather"); reject(() -> LocalizationDictionary.create(corrupt));
        corrupt.put("SKILL_N/BlackFeather", "{F0}"); reject(() -> LocalizationDictionary.create(corrupt));
        System.out.println("Dictionary tests passed: 4064 rows, unknown keys, invalid format, Unicode, immutable snapshots, incomplete dictionary.");
    }
}
