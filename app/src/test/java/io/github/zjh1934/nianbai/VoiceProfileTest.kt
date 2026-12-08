package io.github.zjh1934.nianbai

import io.github.zjh1934.nianbai.core.derive.NbState
import io.github.zjh1934.nianbai.core.derive.VoiceProfile
import io.github.zjh1934.nianbai.core.derive.VoiceProfiles
import io.github.zjh1934.nianbai.core.tts.SynthParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * 0.7.7 · 三种音色模式各自一份设置，切模式不串味。
 * 只测纯逻辑（snapshot / applied / seed），不碰 JSON，避免 android.jar stub。
 */
class VoiceProfileTest {

    @Test fun threeModesAreIndependent() {
        val s = NbState()
        val map = VoiceProfiles.seed(s).toMutableMap()
        val tweaked = map.getValue("base").copy(
            params = SynthParams(temperature = 0.1f),
            previewText = "只给参考音频模式的一句",
            gapMs = 0,
            refText = "这段录音里念的是…",
        )
        map["base"] = tweaked

        assertEquals(0.9f, map.getValue("voice_design").params.temperature, 0.0001f)
        assertEquals(0.9f, map.getValue("custom_voice").params.temperature, 0.0001f)
        assertEquals(0.1f, map.getValue("base").params.temperature, 0.0001f)
        assertEquals("你好，这是声册。", map.getValue("voice_design").previewText)
        assertEquals("", map.getValue("voice_design").refText)
        assertEquals(300, map.getValue("voice_design").gapMs)
    }

    @Test fun snapshotThenAppliedRoundTrips() {
        val s = NbState().copy(
            voiceMode = "custom_voice",
            speaker = "vivian",
            presetId = "P01",
            extraInstruct = "慢一点念",
            previewText = "今天天气不错",
            voiceRef = "/files/voice_ref.wav",
            gapMs = 600,
            gateRetries = 2,
            siteNoise = false,
        )
        val p = VoiceProfiles.snapshot(s)
        val back = VoiceProfiles.applied(NbState(), p)
        assertEquals("custom_voice", back.voiceMode)
        assertEquals("vivian", back.speaker)
        assertEquals("P01", back.presetId)
        assertEquals("慢一点念", back.extraInstruct)
        assertEquals("今天天气不错", back.previewText)
        assertEquals("/files/voice_ref.wav", back.voiceRef)
        assertEquals(600, back.gapMs)
        assertEquals(2, back.gateRetries)
        assertEquals(false, back.siteNoise)
    }

    @Test fun switchingProfileReplacesTheWholeSet() {
        val s = NbState().copy(voiceMode = "voice_design", presetId = "P01", gapMs = 300)
        val custom = VoiceProfile(mode = "custom_voice", speaker = "dylan", gapMs = 0,
            previewText = "预设音色那句")
        val next = VoiceProfiles.applied(s, custom)
        assertEquals("custom_voice", next.voiceMode)
        assertEquals("dylan", next.speaker)
        assertEquals("", next.presetId)
        assertEquals(0, next.gapMs)
        assertEquals("预设音色那句", next.previewText)
    }

    @Test fun modesCoverExactlyThree() {
        assertEquals(listOf("voice_design", "custom_voice", "base"), VoiceProfiles.MODES)
        assertNotEquals(VoiceProfiles.MODES[0], VoiceProfiles.MODES[2])
    }
}
