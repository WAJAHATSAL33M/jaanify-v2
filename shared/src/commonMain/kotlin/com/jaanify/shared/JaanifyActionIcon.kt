package com.jaanify.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.unit.dp
import com.jaanify.shared.resources.Res
import com.jaanify.shared.resources.action_mic
import com.jaanify.shared.resources.action_mic_off
import com.jaanify.shared.resources.action_speaker
import com.jaanify.shared.resources.action_speaker_off
import com.jaanify.shared.resources.action_camera
import com.jaanify.shared.resources.action_camera_off
import com.jaanify.shared.resources.action_flip
import com.jaanify.shared.resources.action_eye
import com.jaanify.shared.resources.action_eye_off
import com.jaanify.shared.resources.action_call
import com.jaanify.shared.resources.action_end_call
import org.jetbrains.compose.resources.painterResource

/** Shared vector glyphs: no bitmap scaling, network access, or platform-specific font. */
@Composable
fun JaanifyActionIcon(name: String, tint: Color, modifier: Modifier = Modifier.size(24.dp)) {
    val resource = when (name) {
        "mic" -> Res.drawable.action_mic
        "mic_off" -> Res.drawable.action_mic_off
        "speaker" -> Res.drawable.action_speaker
        "speaker_off" -> Res.drawable.action_speaker_off
        "camera" -> Res.drawable.action_camera
        "camera_off" -> Res.drawable.action_camera_off
        "flip" -> Res.drawable.action_flip
        "eye" -> Res.drawable.action_eye
        "eye_off" -> Res.drawable.action_eye_off
        "call" -> Res.drawable.action_call
        "end_call" -> Res.drawable.action_end_call
        else -> Res.drawable.action_call
    }
    Image(painterResource(resource), contentDescription = null, modifier = modifier, colorFilter = ColorFilter.tint(tint))
}
