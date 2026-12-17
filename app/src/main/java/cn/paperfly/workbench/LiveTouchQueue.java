package cn.paperfly.workbench;

import java.util.ArrayDeque;
import java.util.Iterator;

/**
 * Pure-Java FIFO input dispatch queue that preserves strict ordering for focus, keys, and touch
 * transitions while bounding queued ACTION_MOVE backlog per display under unbuffered high-rate input.
 */
final class LiveTouchQueue {
    static final int DEFAULT_MAX_QUEUED_MOVES = 2;
    static final int STYLUS_MAX_QUEUED_MOVES = 8;
    static final int HOVER_MAX_QUEUED_MOVES = 1;
    static final int MAX_TOTAL_COALESCABLE_PER_DISPLAY = STYLUS_MAX_QUEUED_MOVES + HOVER_MAX_QUEUED_MOVES;
    static final int COALESCE_NONE = 0;
    static final int COALESCE_MOVE = 1;
    static final int COALESCE_STYLUS_MOVE = 2;
    static final int COALESCE_HOVER_MOVE = 3;
    static final int KIND_RUNNABLE = 0;
    static final int KIND_TOUCH = 1;
    static final int KIND_KEY = 2;
    static final int KIND_FOCUS = 3;

    static final class Item {
        final int kind;
        final int displayId;
        final boolean coalescableMove;
        final int coalesceGroup;
        final int maxQueued;
        final int pointerCount;
        final Runnable run;
        final Runnable onDrop;
        final Object payload;
        final Object token;

        Item(int displayId, boolean coalescableMove, int pointerCount, Runnable run, Runnable onDrop) {
            this.kind = KIND_RUNNABLE;
            this.displayId = displayId;
            this.coalescableMove = coalescableMove;
            this.coalesceGroup = coalescableMove ? COALESCE_MOVE : COALESCE_NONE;
            this.maxQueued = 0;
            this.pointerCount = pointerCount;
            this.run = run;
            this.onDrop = onDrop;
            this.payload = null;
            this.token = null;
        }

        private Item(int kind, int displayId, boolean coalescableMove, int coalesceGroup, int maxQueued,
                int pointerCount, Object payload, Object token) {
            this.kind = kind;
            this.displayId = displayId;
            this.coalescableMove = coalescableMove;
            this.coalesceGroup = coalesceGroup;
            this.maxQueued = maxQueued;
            this.pointerCount = pointerCount;
            this.run = null;
            this.onDrop = null;
            this.payload = payload;
            this.token = token;
        }

        static Item touch(int displayId, boolean coalescableMove, int pointerCount, Object event, Object token) {
            return touch(displayId, coalescableMove ? COALESCE_MOVE : COALESCE_NONE, 0, pointerCount, event, token);
        }

        static Item touch(int displayId, int coalesceGroup, int maxQueued, int pointerCount, Object event, Object token) {
            return new Item(KIND_TOUCH, displayId, coalesceGroup != COALESCE_NONE, coalesceGroup,
                    Math.max(0, maxQueued), pointerCount, event, token);
        }

        static Item key(int displayId, Object event, Object token) {
            return new Item(KIND_KEY, displayId, false, COALESCE_NONE, 0, 0, event, token);
        }

        static Item focus(int displayId, Object token) {
            return new Item(KIND_FOCUS, displayId, false, COALESCE_NONE, 0, 0, null, token);
        }
    }

    private final ArrayDeque<Item> queue = new ArrayDeque<>();
    private final int maxQueuedMoves;

    LiveTouchQueue() {
        this(DEFAULT_MAX_QUEUED_MOVES);
    }

    LiveTouchQueue(int maxQueuedMoves) {
        this.maxQueuedMoves = Math.max(1, maxQueuedMoves);
    }

    Item enqueue(Item item) {
        if (item == null || (item.kind == KIND_RUNNABLE && item.run == null)) return null;
        Item dropped = null;
        synchronized (this) {
            if (item.coalescableMove && !queue.isEmpty()) {
                int limit = item.maxQueued > 0 ? item.maxQueued : maxQueuedMoves;
                int totalLimit = Math.max(MAX_TOTAL_COALESCABLE_PER_DISPLAY, Math.max(limit, maxQueuedMoves));
                // Scan the contiguous coalescable tail for this display, stopping only at non-coalescable
                // barriers (DOWN/UP/POINTER_DOWN/POINTER_UP/CANCEL/KEY/FOCUS) so ordering across barriers
                // stays exact while interleaved MOVE/STYLUS_MOVE/HOVER_MOVE cannot bypass backlog caps.
                int matchingTail = 0;
                int totalTail = 0;
                Item oldestMatching = null;
                Item oldestHover = null;
                Item oldestCoalescable = null;
                Iterator<Item> reverse = queue.descendingIterator();
                while (reverse.hasNext()) {
                    Item candidate = reverse.next();
                    if (candidate.displayId != item.displayId) continue;
                    if (!candidate.coalescableMove) break;
                    totalTail++;
                    oldestCoalescable = candidate;
                    if (candidate.coalesceGroup == COALESCE_HOVER_MOVE) {
                        oldestHover = candidate;
                    }
                    if (candidate.coalesceGroup == item.coalesceGroup
                            && candidate.pointerCount == item.pointerCount) {
                        matchingTail++;
                        oldestMatching = candidate;
                    }
                }
                if (matchingTail >= limit && oldestMatching != null) {
                    queue.remove(oldestMatching);
                    dropped = oldestMatching;
                } else if (totalTail >= totalLimit) {
                    Item victim = oldestHover != null ? oldestHover : oldestCoalescable;
                    if (victim != null) {
                        queue.remove(victim);
                        dropped = victim;
                    }
                }
            }
            queue.addLast(item);
            notify();
        }
        if (dropped != null && dropped.onDrop != null) {
            dropped.onDrop.run();
        }
        return dropped;
    }

    synchronized Item poll() {
        return queue.pollFirst();
    }

    Item take() throws InterruptedException {
        synchronized (this) {
            while (queue.isEmpty()) {
                wait();
            }
            return queue.removeFirst();
        }
    }

    synchronized int size() {
        return queue.size();
    }
}
