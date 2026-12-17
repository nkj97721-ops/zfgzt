package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class InputFocusGateTest {
    @Test public void initialOrInvalidDisplayRequiresFocusOnTouch() {
        InputFocusGate gate = new InputFocusGate();
        assertEquals(-1, gate.currentDisplay());
        assertTrue(gate.shouldRequestFocusOnTouch(42));
        assertTrue(gate.shouldRequestFocusOnTouch(0));
        assertTrue(gate.shouldRequestFocusOnTouch(-1));
    }

    @Test public void consecutiveTouchesOnFocusedDisplaySkipRedundantFocusRequests() {
        InputFocusGate gate = new InputFocusGate();
        gate.recordFocusRequested(42);
        assertFalse(gate.shouldRequestFocusOnTouch(42));
        assertFalse(gate.shouldRequestFocusOnTouch(42));
        assertTrue(gate.shouldRequestFocusOnTouch(43));
    }

    @Test public void hostFocusOrInvalidationRearmsNextAppTouchFocus() {
        InputFocusGate gate = new InputFocusGate();
        gate.recordFocusRequested(42);
        gate.recordFocusRequested(0);
        assertEquals(0, gate.currentDisplay());
        assertTrue(gate.shouldRequestFocusOnTouch(42));

        gate.recordFocusRequested(42);
        gate.invalidate();
        assertEquals(-1, gate.currentDisplay());
        assertTrue(gate.shouldRequestFocusOnTouch(42));
    }
}
