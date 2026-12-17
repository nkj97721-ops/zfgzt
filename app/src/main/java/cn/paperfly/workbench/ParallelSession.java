package cn.paperfly.workbench;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Selects existing workspace cards for the session's tiled view. */
final class ParallelSession {
    static final int MAX_VISIBLE = 4;
    static final String ADD_NEW = "@add-new-slot";
    private static final String INSERT_PREFIX = "@insert-slot-";

    static String insertionTarget(int slot) { return INSERT_PREFIX + slot; }
    static boolean isInsertionTarget(String target) { return target != null && target.startsWith(INSERT_PREFIX); }
    static int insertionSlot(String target) {
        if (!isInsertionTarget(target)) return -1;
        try { return Integer.parseInt(target.substring(INSERT_PREFIX.length())); }
        catch (NumberFormatException ignored) { return -1; }
    }
    static int displayedSlot(int actualSlot, int insertionSlot, int count) {
        if (actualSlot < 0) return -1;
        int displayed = insertionSlot >= 0 && actualSlot >= insertionSlot ? actualSlot + 1 : actualSlot;
        return displayed >= count ? -1 : displayed;
    }

    private List<String> available = Collections.emptyList();
    private final List<String> visible = new ArrayList<>(MAX_VISIBLE);

    void sync(List<String> orderedCardIds) {
        if (available.equals(orderedCardIds)) return;
        List<String> previouslyAvailable = available;
        available = new ArrayList<>(orderedCardIds);
        visible.retainAll(available);
        for (String cardId : available) {
            if (visible.size() == MAX_VISIBLE) break;
            if (!previouslyAvailable.contains(cardId) && !visible.contains(cardId)) visible.add(cardId);
        }
        if (visible.isEmpty() && !available.isEmpty()) visible.add(available.get(0));
    }

    void clear() {
        available = Collections.emptyList();
        visible.clear();
    }

    int indexOf(String cardId) {
        return visible.indexOf(cardId);
    }

    int size() {
        return visible.size();
    }

    boolean needsReplacementTarget(String cardId) {
        return visible.size() == MAX_VISIBLE && !visible.contains(cardId);
    }

    List<String> visibleCardIds() {
        return Collections.unmodifiableList(new ArrayList<>(visible));
    }

    String replacementTarget(String preferredCardId) {
        if (visible.contains(preferredCardId)) return preferredCardId;
        return visible.isEmpty() ? null : visible.get(0);
    }

    boolean reveal(String cardId, String focusedCardId) {
        if (!available.contains(cardId) || visible.contains(cardId)) return false;
        if (visible.size() < MAX_VISIBLE) {
            visible.add(cardId);
        } else {
            int focusedSlot = indexOf(focusedCardId);
            if (focusedSlot < 0) return false;
            visible.set(focusedSlot, cardId);
        }
        return true;
    }

    boolean drop(String cardId, String targetCardId) {
        if (isInsertionTarget(targetCardId)) {
            int slot = insertionSlot(targetCardId);
            if (!available.contains(cardId) || visible.contains(cardId) || visible.size() >= MAX_VISIBLE
                    || slot < 0 || slot > visible.size()) return false;
            visible.add(slot, cardId);
            return true;
        }
        if (ADD_NEW.equals(targetCardId)) {
            if (!available.contains(cardId)) return false;
            if (visible.contains(cardId)) return true;
            if (visible.size() >= MAX_VISIBLE) return false;
            visible.add(cardId);
            return true;
        }
        return place(cardId, targetCardId);
    }

    void conceal(String cardId) {
        visible.remove(cardId);
    }

    boolean place(String cardId, String targetCardId) {
        int targetSlot = indexOf(targetCardId);
        if (targetSlot < 0 || !available.contains(cardId)) return false;
        int sourceSlot = indexOf(cardId);
        if (sourceSlot == targetSlot) return false;
        if (sourceSlot < 0) visible.set(targetSlot, cardId);
        else Collections.swap(visible, sourceSlot, targetSlot);
        return true;
    }
}
