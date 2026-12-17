package cn.paperfly.workbench;

import static org.junit.Assert.*;
import org.junit.Test;

public final class EntryPresentationTest {
    @Test public void automaticEntryHidesHomeWhileConnectionCanStillAttach(){
        assertTrue(EntryPresentation.hideHome(true,false,false,false,false));
    }

    @Test public void connectedAutomaticEntryNeverExposesHome(){
        assertTrue(EntryPresentation.hideHome(true,true,false,true,false));
        assertTrue(EntryPresentation.hideHome(true,false,false,true,false));
    }

    @Test public void disconnectedFallbackEventuallyShowsConnectionHome(){
        assertFalse(EntryPresentation.hideHome(true,true,false,false,false));
    }

    @Test public void explicitHomeIsNeverHiddenByAutomaticRecovery(){
        assertFalse(EntryPresentation.hideHome(false,false,false,false,false));
        assertFalse(EntryPresentation.hideHome(false,false,false,true,false));
        assertFalse(EntryPresentation.hideHome(false,true,false,false,true));
    }

    @Test public void stageRoutingKeepsHomeHidden(){
        assertTrue(EntryPresentation.hideHome(false,false,true,false,false));
    }

    @Test public void rootAttemptExtendsReconnectWaitUntilItFinishes(){
        assertTrue(EntryPresentation.hideHome(true,true,false,false,true));
        assertFalse(EntryPresentation.hideHome(true,true,false,false,false));
        assertTrue(EntryPresentation.hideHome(true,true,false,true,false));
    }
}
