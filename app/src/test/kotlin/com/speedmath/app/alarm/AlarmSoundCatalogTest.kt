package com.speedmath.app.alarm

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlarmSoundCatalogTest {
    @Test
    fun allSixBundledSoundsHaveUniqueKeysAndValidResources() {
        val sounds = AlarmSoundCatalog.bundledSounds
        assertEquals(6, sounds.size)
        assertEquals(6, sounds.map { it.key }.distinct().size)
        assertTrue(sounds.all { it.rawResId != 0 && it.label.isNotBlank() })
    }

    @Test
    fun bundledAndExternalSelectionKeysParseProperly() {
        assertEquals(AlarmSoundCatalog.defaultSound.key, AlarmSoundCatalog.selectedBundledKey(null))
        assertEquals(
            "danger_siren",
            AlarmSoundCatalog.selectedBundledKey(AlarmSoundCatalog.bundledUriValue("danger_siren"))
        )
        assertNull(AlarmSoundCatalog.selectedBundledKey("content://media/external/audio/123"))
    }
}

