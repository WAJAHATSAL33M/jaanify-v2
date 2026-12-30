package com.jaanify.app

import android.view.SurfaceView
import com.jaanify.shared.JaanifyDesign
import com.jaanify.shared.JaanifyActionIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val CallPink = JaanifyDesign.primary
private val CallDark = JaanifyDesign.call
private val CallBlush = JaanifyDesign.soft

@Composable
internal fun NativeCallOverlay(controller: AndroidCallController) {
    val state by controller.ui.collectAsState()
    val call = state.call
    MaterialTheme(colorScheme = JaanifyDesign.colors, typography = JaanifyDesign.typography, shapes = JaanifyDesign.shapes) {
        if (call != null || state.busy) {
            Dialog(onDismissRequest = {}, properties = DialogProperties(
                dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false
            )) {
                Column(Modifier.fillMaxSize().background(CallDark).safeDrawingPadding().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Jaanify", color = CallBlush, fontWeight = FontWeight.ExtraBold, fontSize = 25.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(if (call?.video == true) "Video call" else "Voice call", color = Color.White.copy(alpha = .7f))
                    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center) {
                        if (call?.video == true && state.joined) {
                            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(JaanifyDesign.sheetRadius)).background(Color.Black)) {
                                val remoteUid = state.remoteUid
                                if (remoteUid != null) key(remoteUid) {
                                    AndroidView(factory = { context ->
                                        SurfaceView(context).also { controller.bindRemote(it, remoteUid) }
                                    }, modifier = Modifier.fillMaxSize())
                                } else Text(state.connection, color = Color.White, modifier = Modifier.align(Alignment.Center))
                                if (state.camera) AndroidView(factory = { context ->
                                    SurfaceView(context).also { it.setZOrderMediaOverlay(true); controller.bindLocal(it) }
                                }, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).width(110.dp).height(156.dp))
                            }
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Box(Modifier.size(112.dp).clip(CircleShape).background(CallBlush), contentAlignment = Alignment.Center) {
                                    Text(state.name.trim().take(1).uppercase().ifBlank { "J" }, fontSize = 48.sp,
                                        color = CallPink, fontWeight = FontWeight.Bold)
                                }
                                Text(state.name.ifBlank { "Jaanify member" }, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text(when {
                                    call == null -> "Starting call…"
                                    call.status == "ringing" && state.incoming -> "Incoming call"
                                    call.status == "ringing" -> "Ringing…"
                                    else -> state.connection
                                }, color = CallBlush)
                                if (state.busy) CircularProgressIndicator(color = CallPink, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                    if (call?.video == true && state.joined) Text(state.connection, color = CallBlush, fontSize = 14.sp)
                    state.error?.let { Text(it, color = CallBlush, modifier = Modifier.padding(8.dp)) }
                    if (call?.status == "ringing" && state.incoming) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = controller::end, enabled = !state.busy, colors = ButtonDefaults.buttonColors(containerColor = JaanifyDesign.error),
                                shape = RoundedCornerShape(JaanifyDesign.fieldRadius), modifier = Modifier.weight(1f).heightIn(min = 58.dp)) {
                                JaanifyActionIcon("end_call", Color.White, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Decline")
                            }
                            Button(onClick = controller::accept, enabled = !state.busy, colors = ButtonDefaults.buttonColors(containerColor = JaanifyDesign.success),
                                shape = RoundedCornerShape(JaanifyDesign.fieldRadius), modifier = Modifier.weight(1f).heightIn(min = 58.dp)) {
                                JaanifyActionIcon("call", Color.White, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text("Accept")
                            }
                        }
                    } else if (call != null) {
                        if (call.status == "active" && state.joined) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CallControl(if (state.muted) "Unmute" else "Mute", if (state.muted) "mic_off" else "mic", state.muted, Modifier.weight(1f), onClick = controller::toggleMute)
                                CallControl(if (state.speaker) "Earpiece" else "Speaker", if (state.speaker) "speaker" else "speaker_off", state.speaker, Modifier.weight(1f), onClick = controller::toggleSpeaker)
                            }
                            if (call.video) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CallControl(if (state.camera) "Camera off" else "Camera on", if (state.camera) "camera" else "camera_off", !state.camera, Modifier.weight(1f), onClick = controller::toggleCamera)
                                CallControl("Flip camera", "flip", false, Modifier.weight(1f), enabled = state.camera, onClick = controller::switchCamera)
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Button(onClick = controller::end, enabled = !state.busy,
                            colors = ButtonDefaults.buttonColors(containerColor = JaanifyDesign.error),
                            shape = RoundedCornerShape(JaanifyDesign.fieldRadius), modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp)) {
                            JaanifyActionIcon("end_call", Color.White, Modifier.size(22.dp)); Spacer(Modifier.width(8.dp)); Text(if (call.status == "ringing") "Cancel call" else "End call")
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                }
            }
        } else if (state.error != null) {
            AlertDialog(onDismissRequest = controller::dismissError, title = { Text("Jaanify calls") },
                text = { Text(state.error.orEmpty()) }, confirmButton = {
                    TextButton(onClick = controller::dismissError) { Text("OK") }
                })
        }
    }
}

@Composable
private fun CallControl(label: String, icon: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 64.dp),
        shape = RoundedCornerShape(JaanifyDesign.fieldRadius),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = if (selected) JaanifyDesign.soft else Color.White.copy(alpha = .12f),
            contentColor = if (selected) JaanifyDesign.deep else Color.White),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            JaanifyActionIcon(icon, LocalContentColor.current, Modifier.size(22.dp))
            Text(label, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}
