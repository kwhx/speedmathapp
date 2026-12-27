package com.speedmath.app.alarm

import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.Log
import androidx.annotation.RawRes
import com.speedmath.app.R

data class BundledAlarmSound(
    val key: String,
    val label: String,
    @param:RawRes val rawResId: Int
)

data class AttachedAudioEffects(
    val dynamicsProcessing: DynamicsProcessing? = null,
    val loudnessEnhancer: LoudnessEnhancer? = null
) {
    fun release() {
        runCatching {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
        }
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
    }
}

object AlarmSoundCatalog {
    const val BUNDLED_PREFIX = "bundled:"
    private const val TAG = "AlarmSoundCatalog"
    private const val FALLBACK_LOUDNESS_BOOST_MB = 1200

    val bundledSounds: List<BundledAlarmSound> = listOf(
        BundledAlarmSound("bazooka", "Bazooka Bass Boosted", R.raw.alarm),
        BundledAlarmSound("danger_siren", "Danger Alarm Siren", R.raw.alarm_danger_siren),
        BundledAlarmSound("aura_loud", "Aura Very Loud", R.raw.alarm_aura),
        BundledAlarmSound("roblox_horror", "Roblox Horror Theme", R.raw.alarm_roblox_horror),
        BundledAlarmSound("gta_sa", "GTA San Andreas Boosted", R.raw.alarm_gta_sa),
        BundledAlarmSound("classic", "Classic Alarm (Boosted)", R.raw.alarm_classic)
    )

    val defaultSound: BundledAlarmSound = bundledSounds.first()

    fun bundledUriValue(key: String): String = "$BUNDLED_PREFIX$key"

    fun selectedBundledKey(customAlarmUri: String?): String? {
        if (customAlarmUri.isNullOrBlank()) return defaultSound.key
        if (customAlarmUri.startsWith(BUNDLED_PREFIX)) {
            return customAlarmUri.removePrefix(BUNDLED_PREFIX)
        }
        return null
    }

    fun resolveUriCandidates(context: Context, storedUri: String?): List<Uri> {
        val pkg = context.packageName
        val defaultUri = Uri.parse("android.resource://$pkg/${defaultSound.rawResId}")
        if (storedUri.isNullOrBlank()) return listOf(defaultUri)

        if (storedUri.startsWith(BUNDLED_PREFIX)) {
            val key = storedUri.removePrefix(BUNDLED_PREFIX)
            val match = bundledSounds.firstOrNull { it.key == key }
            return if (match != null && match.rawResId != defaultSound.rawResId) {
                listOf(Uri.parse("android.resource://$pkg/${match.rawResId}"), defaultUri)
            } else {
                listOf(defaultUri)
            }
        }

        return listOf(Uri.parse(storedUri), defaultUri)
    }

    fun attachMaxSpeakerEffects(audioSessionId: Int): AttachedAudioEffects {
        val dp = runCatching {
            val eq = DynamicsProcessing.Eq(true, true, 4).apply {
                setBand(0, DynamicsProcessing.EqBand(true, 220f, -18f))   // Cut inaudible sub-bass
                setBand(1, DynamicsProcessing.EqBand(true, 900f, 3f))     // Lower-mid body
                setBand(2, DynamicsProcessing.EqBand(true, 4500f, 9f))    // Peak speaker presence (1-4 kHz)
                setBand(3, DynamicsProcessing.EqBand(true, 20000f, 4f))   // Crisp high-frequency edge
            }
            val limiter = DynamicsProcessing.Limiter(
                true,   // inUse
                true,   // enabled
                0,      // linkGroup
                1f,     // attackTime ms
                50f,    // releaseTime ms
                6f,     // ratio 6:1
                -1.5f,  // threshold dBFS
                4f      // postGain dB
            )
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true, 4,
                false, 0,
                false, 0,
                true
            )
                .setInputGainAllChannelsTo(0f)
                .setPreEqAllChannelsTo(eq)
                .setLimiterAllChannelsTo(limiter)
                .build()

            DynamicsProcessing(0, audioSessionId, cfg).apply {
                enabled = true
            }
        }.onFailure { err ->
            Log.w(TAG, "DynamicsProcessing unavailable, falling back to LoudnessEnhancer", err)
        }.getOrNull()

        if (dp != null) {
            return AttachedAudioEffects(dynamicsProcessing = dp)
        }

        val le = runCatching {
            LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(FALLBACK_LOUDNESS_BOOST_MB)
                enabled = true
            }
        }.getOrNull()

        return AttachedAudioEffects(loudnessEnhancer = le)
    }
}

