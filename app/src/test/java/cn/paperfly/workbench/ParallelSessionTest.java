package cn.paperfly.workbench;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ParallelSessionTest {
    @Test public void firstFourCardsAreVisibleAndRevealUsesTheFocusedSlot() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e", "f"));
        assertSlots(session, "a", "b", "c", "d");
        assertEquals(-1, session.indexOf("e"));
        assertEquals(-1, session.indexOf("f"));

        assertTrue(session.reveal("e", "b"));
        assertSlots(session, "a", "e", "c", "d");
        assertEquals(-1, session.indexOf("b"));
        assertFalse(session.reveal("e", "a"));
        assertFalse(session.reveal("unknown", "e"));
        assertSlots(session, "a", "e", "c", "d");

        assertFalse(session.reveal("f", "b"));
        assertSlots(session, "a", "e", "c", "d");
        assertEquals("a", session.replacementTarget("b"));
        assertTrue(session.reveal("b", session.replacementTarget("e")));
        assertSlots(session, "a", "b", "c", "d");
    }

    @Test public void syncCompactsVisibleTilesAndDoesNotRevealPreviouslyHiddenCards() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e", "f"));
        session.reveal("f", "b");

        session.sync(List.of("e", "b", "c", "d", "f"));
        assertSlots(session, "f", "c", "d");
        assertEquals(-1, session.indexOf("a"));
        assertEquals(-1, session.indexOf("b"));
        assertEquals(-1, session.indexOf("e"));
        assertFalse(session.reveal("a", "f"));

        assertTrue(session.reveal("e", "f"));
        assertSlots(session, "f", "c", "d", "e");
        session.sync(List.of("e", "c"));
        assertSlots(session, "c", "e");
    }

    @Test public void syncAddsNewCardsBeforePreviouslyHiddenCards() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        session.sync(List.of("b", "c", "e", "f"));
        assertSlots(session, "b", "c", "f");
        assertEquals(-1, session.indexOf("e"));
    }

    @Test public void closingTheLastVisibleCardContinuesWithAHiddenCard() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        session.sync(List.of("a", "e"));
        assertSlots(session, "a");
        session.sync(List.of("e"));
        assertSlots(session, "e");
    }

    @Test public void placeSwapsVisibleCardsAndLeavesOtherTilesInOrder() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));

        assertTrue(session.place("a", "d"));
        assertSlots(session, "d", "b", "c", "a");
    }

    @Test public void placeReplacesTheHitTileWithAHiddenCard() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));

        assertTrue(session.place("e", "b"));
        assertSlots(session, "a", "e", "c", "d");
        assertEquals(-1, session.indexOf("b"));
        assertTrue(session.reveal("b", "e"));
        assertSlots(session, "a", "b", "c", "d");
    }

    @Test public void placeMovesAnAutomaticallyAddedCardToTheHitTile() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c"));
        session.sync(List.of("a", "b", "c", "d"));

        assertTrue(session.place("d", "b"));
        assertSlots(session, "a", "d", "c", "b");
    }

    @Test public void placeRejectsMissingHiddenOrSameTargetsWithoutMutation() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));

        assertFalse(session.place("missing", "b"));
        assertFalse(session.place("a", "missing"));
        assertFalse(session.place("a", "e"));
        assertFalse(session.place("a", "a"));
        assertSlots(session, "a", "b", "c", "d");
    }

    @Test public void canonicalReorderingKeepsSessionTilesUntilCleared() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        session.reveal("e", "b");
        List<String> reordered = List.of("b", "e", "c", "d", "a");

        session.sync(reordered);
        assertSlots(session, "a", "e", "c", "d");
        session.clear();
        assertEquals(-1, session.indexOf("a"));
        assertFalse(session.reveal("e", "a"));

        session.sync(reordered);
        assertSlots(session, "b", "e", "c", "d");
    }

    @Test public void fullSessionRequiresAnExplicitTargetOnlyForHiddenCards() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        assertTrue(session.needsReplacementTarget("e"));
        assertTrue(session.needsReplacementTarget("new"));
        assertFalse(session.needsReplacementTarget("a"));

        session.sync(List.of("a", "b", "c", "e"));
        assertFalse(session.needsReplacementTarget("e"));
        assertFalse(session.needsReplacementTarget("new"));
    }

    @Test public void visibleCardIdsFollowSlotsAndCannotBeMutatedByThePicker() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        session.reveal("e", "b");
        assertEquals(List.of("a", "e", "c", "d"), session.visibleCardIds());
        boolean rejected = false;
        try { session.visibleCardIds().clear(); } catch (UnsupportedOperationException expected) { rejected = true; }
        assertTrue(rejected);
        assertSlots(session, "a", "e", "c", "d");
    }

    @Test public void addZoneAddsHiddenCardAndVisibleCardsStillSwap() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        session.sync(List.of("a", "b", "c", "e"));
        assertTrue(session.drop("e", ParallelSession.ADD_NEW));
        assertSlots(session, "a", "b", "c", "e");

        assertTrue(session.drop("a", "b"));
        assertSlots(session, "b", "a", "c", "e");
    }

    @Test public void existingTileIsReplacedEvenWhenSpaceIsAvailable() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        session.sync(List.of("a", "b", "c", "e"));
        assertTrue(session.drop("e", "a"));
        assertSlots(session, "e", "b", "c");

        session.sync(List.of("e", "b", "c", "d", "a"));
        assertTrue(session.drop("a", "b"));
        assertSlots(session, "e", "a", "c", "d");
    }

    @Test public void concealLetsANewCardReplaceItsDropTargetInsteadOfAppending() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c"));
        session.sync(List.of("a", "b", "c", "d"));
        assertSlots(session, "a", "b", "c", "d");
        session.conceal("d");
        assertSlots(session, "a", "b", "c");
        assertTrue(session.drop("d", "a"));
        assertSlots(session, "d", "b", "c");
    }

    @Test public void edgeInsertionAddsHiddenCardAtThePreviewedSlot() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "new"));
        session.conceal("new");
        assertTrue(session.drop("new", ParallelSession.insertionTarget(1)));
        assertSlots(session, "a", "new", "b", "c");
    }

    @Test public void edgeInsertionRejectsVisibleFullMissingAndInvalidSlots() {
        ParallelSession session = new ParallelSession();
        session.sync(List.of("a", "b", "c", "d", "e"));
        assertFalse(session.drop("a", ParallelSession.insertionTarget(1)));
        assertFalse(session.drop("e", ParallelSession.insertionTarget(4)));
        assertFalse(session.drop("missing", ParallelSession.insertionTarget(1)));
        assertFalse(session.drop("e", ParallelSession.insertionTarget(-1)));
        assertSlots(session, "a", "b", "c", "d");
    }

    @Test public void previewSlotsShiftExistingCardsAndHideOverflowingNewCard() {
        assertEquals(0, ParallelSession.displayedSlot(0, 1, 4));
        assertEquals(2, ParallelSession.displayedSlot(1, 1, 4));
        assertEquals(3, ParallelSession.displayedSlot(2, 1, 4));
        assertEquals(-1, ParallelSession.displayedSlot(3, 1, 4));
        assertEquals(2, ParallelSession.displayedSlot(2, -1, 3));
    }

    private static void assertSlots(ParallelSession session, String... names) {
        assertEquals(names.length, session.size());
        for (int index = 0; index < names.length; index++) {
            assertEquals(index, session.indexOf(names[index]));
        }
    }
}
