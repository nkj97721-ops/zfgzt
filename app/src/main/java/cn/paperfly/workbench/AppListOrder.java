package cn.paperfly.workbench;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The application directory always uses one stable alphabetical order. */
final class AppListOrder {
    // Kept as compatibility values for older saved callers; the picker exposes NAME only.
    enum Mode {
        RECENT("名称 A–Z"), NAME("名称 A–Z"), INSTALLED("名称 A–Z");

        final String label;
        Mode(String label) { this.label = label; }
    }

    static List<AppCatalog.Entry> sorted(List<AppCatalog.Entry> entries, Mode mode,
                                         List<String> recent, Map<String, Long> installed) {
        Comparator<AppCatalog.Entry> byName = Comparator
                .comparing((AppCatalog.Entry entry) -> entry.nameKey)
                .thenComparing(entry -> entry.name.toUpperCase(java.util.Locale.ROOT))
                .thenComparing(entry -> entry.component);
        List<AppCatalog.Entry> result = new ArrayList<>(entries);
        result.sort(byName);
        return result;
    }
}
