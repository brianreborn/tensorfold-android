package com.thinkoff.tensorfold;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static com.thinkoff.tensorfold.ToolDisplay.*;

public class ToolDisplayTest {
    @Test public void cycleUsesOneControl() {
        assertEquals(FORMATTED, COLLAPSED.next());
        assertEquals(RAW, FORMATTED.next());
        assertEquals(COLLAPSED, RAW.next());
    }

    @Test public void existingPreferencesChooseTheInitialMode() {
        assertEquals(COLLAPSED, ToolDisplay.fromPreferences(false, false));
        assertEquals(COLLAPSED, ToolDisplay.fromPreferences(false, true));
        assertEquals(FORMATTED, ToolDisplay.fromPreferences(true, false));
        assertEquals(RAW, ToolDisplay.fromPreferences(true, true));
    }
}
