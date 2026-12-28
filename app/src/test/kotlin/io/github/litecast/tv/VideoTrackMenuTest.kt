/*
 * Copyright (C) 2026 LiteCast contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package io.github.litecast.tv

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.jqssun.airplay.Prefs
import io.github.jqssun.airplay.renderer.MediaTrackItem
import io.github.jqssun.airplay.renderer.SubtitleCue
import io.github.jqssun.airplay.renderer.VideoTracksState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "zh-rCN-w960dp-h540dp-land-television-xhdpi")
class VideoTrackMenuTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun unsupportedAudioTrackIsShownDisabledAndSupportedTracksSelectCleanly() {
        val state = VideoTracksState(
            audioTracks = listOf(
                MediaTrackItem(0, 0, "英语", "AAC 5.1", selected = true, supported = true),
                MediaTrackItem(1, 0, "日语", "DTS-HD 7.1", selected = false, supported = false),
                MediaTrackItem(2, 0, "中文", "E-AC-3 5.1", selected = false, supported = true),
            ),
            subtitleTracks = listOf(
                MediaTrackItem(3, 0, "简体中文", "SRT", selected = true, supported = true),
                MediaTrackItem(4, 0, "法语", "ASS", selected = false, supported = true),
            ),
            subtitlesDisabled = false,
        )
        var pickedAudio: MediaTrackItem? = null
        var pickedSub: MediaTrackItem? = null
        var disabledSubs = false

        compose.setContent {
            LiteCastTheme {
                TrackSelectionOverlay(
                    tracks = state,
                    onSelectAudio = { pickedAudio = it },
                    onSelectSubtitle = { pickedSub = it },
                    onDisableSubtitles = { disabledSubs = true },
                )
            }
        }

        // Initial TV remote focus lands on the currently selected supported audio track.
        compose.onNodeWithText("英语").assertIsFocused()

        // Unsupported DTS-HD track must remain visible with "设备不支持" suffix and be disabled.
        compose.onNodeWithText("DTS-HD 7.1 · 设备不支持").assertIsDisplayed()
        compose.onNodeWithText("日语").assertIsNotEnabled()
        compose.onNodeWithText("日语").performClick()
        assertNull(pickedAudio)

        // Supported audio track can be selected cleanly.
        compose.onNodeWithText("中文").assertIsEnabled()
        compose.onNodeWithText("中文").performClick()
        assertEquals(2, pickedAudio?.groupIndex)

        // Subtitle track and "关闭字幕" work cleanly.
        compose.onNodeWithText("关闭字幕").assertIsEnabled()
        compose.onNodeWithText("关闭字幕").performClick()
        assertTrue(disabledSubs)

        compose.onNodeWithText("简体中文").performClick()
        assertEquals(3, pickedSub?.groupIndex)
    }

    @Test
    fun subtitleOverlayRendersTextCue() {
        compose.setContent {
            LiteCastTheme {
                SubtitleOverlay(cues = listOf(SubtitleCue(text = "测试中文字幕")))
            }
        }
        compose.onNodeWithText("测试中文字幕").assertIsDisplayed()
    }

    @Test
    fun speedOnlyMenuSelectsPresetsFineTunesAndResets() {
        var pickedSpeed: Float? = null
        compose.setContent {
            LiteCastTheme {
                TrackSelectionOverlay(
                    tracks = VideoTracksState(),
                    onSelectAudio = {},
                    onSelectSubtitle = {},
                    onDisableSubtitles = {},
                    speed = 1.0f,
                    onSelectSpeed = { pickedSpeed = it },
                )
            }
        }

        compose.onNodeWithText("播放倍速").assertIsDisplayed()
        compose.onNodeWithTag("speed-preset-1×").assertIsFocused()
        compose.onNodeWithTag("speed-reset").assertIsNotEnabled()

        compose.onNodeWithTag("speed-preset-1.75×").performClick()
        assertEquals(1.75f, pickedSpeed)

        compose.onNodeWithTag("speed-plus").performClick()
        assertEquals(1.05f, pickedSpeed)

        compose.onNodeWithTag("speed-minus").performClick()
        assertEquals(0.95f, pickedSpeed)
    }

    @Test
    fun playbackSpeedHelpersStepWithoutFloatDriftAndFormatCleanly() {
        assertEquals(1.05f, stepPlaybackSpeed(1.0f, 5))
        assertEquals(1.1f, stepPlaybackSpeed(1.05f, 5))
        assertEquals(0.95f, stepPlaybackSpeed(1.0f, -5))
        assertEquals(0.25f, stepPlaybackSpeed(0.25f, -5))
        assertEquals(4.0f, stepPlaybackSpeed(4.0f, 5))
        assertEquals("1×", formatSpeedLabel(1.0f))
        assertEquals("1.1×", formatSpeedLabel(1.1f))
        assertEquals("1.75×", formatSpeedLabel(1.75f))
        assertEquals("1.00×", formatSpeedReadout(1.0f))
        assertEquals("1.05×", formatSpeedReadout(1.05f))
        assertEquals("preset:2", speedMenuTarget(1.0f))
        assertEquals("speed:reset", speedMenuTarget(1.35f))
        assertEquals(-5, speedStepForKeyCode(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        assertEquals(-5, speedStepForKeyCode(KeyEvent.KEYCODE_MEDIA_REWIND))
        assertEquals(5, speedStepForKeyCode(KeyEvent.KEYCODE_MEDIA_NEXT))
        assertEquals(5, speedStepForKeyCode(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD))
        assertNull(speedStepForKeyCode(KeyEvent.KEYCODE_DPAD_LEFT))
        assertNull(speedStepForKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT))
    }

    @Test
    fun clockToggleDefaultsOnAndWorksInMenuAndBadge() {
        assertTrue(Prefs.SHOW_VIDEO_CLOCK.def)
        var shown = true
        compose.setContent {
            LiteCastTheme {
                VideoClockBadge(text = "22:13")
                TrackSelectionOverlay(
                    tracks = VideoTracksState(),
                    onSelectAudio = {},
                    onSelectSubtitle = {},
                    onDisableSubtitles = {},
                    speed = 1.0f,
                    onSelectSpeed = {},
                    showClock = shown,
                    onToggleClock = { shown = !shown },
                )
            }
        }
        compose.onNodeWithTag("video-clock").assertIsDisplayed()
        compose.onNodeWithText("时间：开").assertIsDisplayed()
        compose.onNodeWithTag("clock-toggle").performClick()
        assertEquals(false, shown)

        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 22)
            set(java.util.Calendar.MINUTE, 5)
        }
        assertEquals("22:05", formatClockTime(cal.timeInMillis, is24Hour = true))
        assertEquals("10:05", formatClockTime(cal.timeInMillis, is24Hour = false))
    }
}
