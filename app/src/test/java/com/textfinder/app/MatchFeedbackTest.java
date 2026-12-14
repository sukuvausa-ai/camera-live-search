package com.textfinder.app;

import org.junit.Test;
import static org.junit.Assert.*;

public class MatchFeedbackTest {
    @Test public void continuousMatchesRepeatBeepingAtTheSetInterval() {
        MatchFeedback gate = new MatchFeedback();
        assertFalse(gate.observe(false, 0));
        assertTrue(gate.observe(true, 100));
        assertFalse(gate.observe(true, 200));
        assertFalse(gate.observe(true, 799));
        assertTrue(gate.observe(true, 800));
        assertTrue(gate.observe(true, 1500));
        assertFalse(gate.observe(true, 1600));
    }

    @Test public void missingMatchesStaySilentAndReacquisitionRespectsTheInterval() {
        MatchFeedback gate = new MatchFeedback();
        assertTrue(gate.observe(true, 0));
        assertFalse(gate.observe(false, 500));
        assertFalse(gate.observe(false, 800));
        assertTrue(gate.observe(true, 900));
        assertFalse(gate.observe(false, 2000));
        assertTrue(gate.observe(true, 2100));
    }

    @Test public void newSearchResetsFeedback() {
        MatchFeedback gate = new MatchFeedback();
        assertTrue(gate.observe(true, 10));
        gate.reset();
        assertTrue(gate.observe(true, 20));
    }
}
