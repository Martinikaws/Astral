/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ModulesVisualizerStyleTest {
    @Test fun restoredWaveformUsesTheSupportedDefault() {
        val restored = VisualizerStyle.valueOf("Waveform")
        assertEquals(VisualizerStyle.Ncs, restored.forModules())
    }

    @Test fun supportedSelectionsDoNotChange() {
        assertEquals(VisualizerStyle.Ncs, VisualizerStyle.Ncs.forModules())
        assertEquals(VisualizerStyle.Spectrum, VisualizerStyle.Spectrum.forModules())
    }
}
