package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class MemorySamplingPolicyTest {
    private static void assertNoSchedule(MemorySamplingPolicy policy) {
        for(MemorySamplingPolicy.Trigger trigger:MemorySamplingPolicy.Trigger.values()) {
            assertEquals(MemorySamplingPolicy.NONE,policy.delay(trigger,false));
            assertEquals(MemorySamplingPolicy.NONE,policy.delay(trigger,true));
        }
    }

    @Test public void closedPanelDoesNotSampleRenderOrSchedule() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(false,false,false);
        assertFalse(policy.active());
        assertNoSchedule(policy);
    }

    @Test public void openingSamplesImmediatelyAndCompletionRepeatsEvery15Seconds() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,false);
        assertTrue(policy.active());
        assertEquals(0,policy.delay(MemorySamplingPolicy.Trigger.OPEN,false));
        assertEquals(15000,policy.delay(MemorySamplingPolicy.Trigger.COMPLETE,false));
    }

    @Test public void changesUseTheExistingShortRefreshDelay() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,false);
        assertEquals(1200,policy.delay(MemorySamplingPolicy.Trigger.CHANGED,false));
        assertEquals(1200,policy.delay(MemorySamplingPolicy.Trigger.COMPLETE,true));
    }

    @Test public void closingBeforeCompletionDoesNotRestartThePeriod() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,false);
        assertEquals(0,policy.delay(MemorySamplingPolicy.Trigger.OPEN,false));
        policy.update(false,false,false);
        assertFalse(policy.active());
        assertEquals(MemorySamplingPolicy.NONE,policy.delay(MemorySamplingPolicy.Trigger.COMPLETE,false));
        assertEquals(MemorySamplingPolicy.NONE,policy.delay(MemorySamplingPolicy.Trigger.COMPLETE,true));
    }

    @Test public void stoppedVisiblePanelWaitsForResume() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,true,false);
        assertFalse(policy.active());
        assertNoSchedule(policy);
        policy.update(true,false,false);
        assertTrue(policy.active());
        assertEquals(0,policy.delay(MemorySamplingPolicy.Trigger.OPEN,false));
    }

    @Test public void endingVisiblePanelCannotRestartSampling() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,true);
        assertFalse(policy.active());
        assertNoSchedule(policy);
    }

    @Test public void busyLoaderRetriesOnlyWhilePanelIsActive() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,false);
        assertEquals(1500,policy.delay(MemorySamplingPolicy.Trigger.LOAD_BUSY,false));
        policy.update(true,true,false);
        assertEquals(MemorySamplingPolicy.NONE,policy.delay(MemorySamplingPolicy.Trigger.LOAD_BUSY,false));
        policy.update(false,false,false);
        assertEquals(MemorySamplingPolicy.NONE,policy.delay(MemorySamplingPolicy.Trigger.LOAD_BUSY,false));
    }

    @Test public void summaryAloneSamplesImmediatelyAndPeriodically() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,false,false);
        assertTrue(policy.active());
        assertEquals(0,policy.delay(MemorySamplingPolicy.Trigger.OPEN,false));
        assertEquals(15000,policy.delay(MemorySamplingPolicy.Trigger.COMPLETE,false));
    }

    @Test public void detailAloneKeepsSamplingAfterSummaryCloses() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,false,false);
        policy.update(false,true,false,false);
        assertTrue(policy.active());
        assertEquals(15000,policy.delay(MemorySamplingPolicy.Trigger.COMPLETE,false));
    }

    @Test public void closingTheLastOfBothPanelsStopsAllScheduling() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,true,false,false);
        assertTrue(policy.active());
        policy.update(false,false,false,false);
        assertFalse(policy.active());
        assertNoSchedule(policy);
    }

    @Test public void summaryCannotOverrideStoppedOrEndingState() {
        MemorySamplingPolicy policy=new MemorySamplingPolicy();
        policy.update(true,false,true,false);
        assertFalse(policy.active());
        assertNoSchedule(policy);
        policy.update(true,false,false,true);
        assertFalse(policy.active());
        assertNoSchedule(policy);
    }
}
