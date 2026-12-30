package com.jaanify.app

import android.Manifest
import android.content.pm.PackageManager
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtc2.video.VideoCanvas
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.tasks.await

internal data class NativeCall(
    val id: String, val callerUid: String, val calleeUid: String,
    val callerName: String, val calleeName: String, val video: Boolean,
    val status: String, val ringUntil: Long
) {
    fun incoming(uid: String) = calleeUid == uid
    fun peerName(uid: String) = if (incoming(uid)) callerName else calleeName
}
internal data class CallUi(
    val call: NativeCall? = null, val incoming: Boolean = false, val name: String = "",
    val busy: Boolean = false, val error: String? = null, val joined: Boolean = false,
    val remoteUid: Int? = null, val muted: Boolean = false, val camera: Boolean = false,
    val speaker: Boolean = false, val connection: String = "Connecting…"
)

internal class AndroidCallController(private val activity: ComponentActivity, private val auth: FirebaseAuth) {
    private val functions = FirebaseFunctions.getInstance("us-central1")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow(CallUi())
    val ui: StateFlow<CallUi> = _ui
    private var engine: RtcEngine? = null
    private var poll: Job? = null
    private var joinTimer: Job? = null
    private var visible = false
    private var generation = 0
    private var ownerUid: String? = null
    private var permittedAction: (() -> Unit)? = null
    private var permittedVideo = false
    private var renewal = false
    private var pollingErrors = 0
    private var suppressedCallId: String? = null
    private val permissions = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val action = permittedAction
        permittedAction = null
        if (action != null && visible && allowed(permittedVideo)) action()
        else if (action != null && visible) _ui.value = _ui.value.copy(error = "Microphone and, for video, camera access are required.")
    }
    private val authListener = FirebaseAuth.AuthStateListener {
        if (ownerUid != it.currentUser?.uid) {
            generation++
            ownerUid = it.currentUser?.uid
            permittedAction = null
            suppressedCallId = null
            clear()
            if (visible) refresh()
        }
    }
    init { auth.addAuthStateListener(authListener) }

    private fun allowed(video: Boolean): Boolean =
        ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
            (!video || ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)

    private fun requestPermission(video: Boolean, action: () -> Unit) {
        if (!visible || permittedAction != null) return
        if (allowed(video)) action()
        else {
            permittedAction = action
            permittedVideo = video
            val required = if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                else arrayOf(Manifest.permission.RECORD_AUDIO)
            permissions.launch(required)
        }
    }

    private suspend fun rpc(name: String, fields: Map<String, Any> = emptyMap()): Map<*, *> {
        val data = withTimeout(10_000) { functions.getHttpsCallable(name).call(fields).await().data }
        return data as? Map<*, *> ?: error("Invalid call response")
    }
    private fun parse(data: Map<*, *>, uid: String): NativeCall {
        fun field(key: String) = data[key] as? String ?: ""
        val call = NativeCall(field("id"), field("callerUid"), field("calleeUid"), field("callerName").ifBlank { "Jaanify member" },
            field("calleeName").ifBlank { "Jaanify member" }, field("type") == "video", field("status"),
            (data["ringUntil"] as? Number)?.toLong() ?: 0L)
        require(call.id.matches(Regex("[A-Za-z0-9_-]{1,128}")) && (call.callerUid == uid || call.calleeUid == uid))
        return call
    }
    private fun message(e: Exception): String = when ((e as? FirebaseFunctionsException)?.code) {
        FirebaseFunctionsException.Code.NOT_FOUND -> "Calling service is not available. Confirm the test backend is deployed."
        FirebaseFunctionsException.Code.UNAUTHENTICATED -> "Verify Firebase sign-in and App Check, then try again."
        FirebaseFunctionsException.Code.PERMISSION_DENIED -> "This call is not authorized."
        FirebaseFunctionsException.Code.FAILED_PRECONDITION -> "The call is busy, expired or no longer available."
        FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED -> "Please wait before retrying."
        else -> "Calling connection failed. Try again on a stable connection."
    }
    private fun valid(epoch: Int, uid: String) = visible && generation == epoch && auth.currentUser?.uid == uid

    fun visible(value: Boolean) {
        if (visible == value) return
        visible = value
        if (value) refresh()
        else {
            val call = _ui.value.call
            val uid = auth.currentUser?.uid
            generation++
            permittedAction = null
            poll?.cancel(); poll = null
            // This milestone is foreground-only: release mic/camera immediately
            // when leaving the activity. Incoming ringing calls are not accepted automatically.
            if (call != null && uid != null && (call.status == "active" || !call.incoming(uid))) {
                suppressedCallId = call.id
                scope.launch { bestEffortEnd(call.id, uid) }
            }
            clear()
        }
    }
    fun refresh() {
        if (!visible) return
        poll?.cancel()
        poll = scope.launch {
            while (isActive && visible) {
                val uid = auth.currentUser?.uid
                if (uid != null && !_ui.value.busy) {
                    val epoch = generation
                    try {
                        val prior = _ui.value.call
                        val remote = if (prior != null) parse(rpc("nativeCallStatus", mapOf("callId" to prior.id)), uid)
                        else (rpc("nativeCurrentCall")["call"] as? Map<*, *>)?.let { parse(it, uid) }
                        if (valid(epoch, uid) && !_ui.value.busy) {
                            pollingErrors = 0
                            if (prior != null && remote != null && prior.id == _ui.value.call?.id) {
                                if (remote.status !in listOf("active", "ringing")) {
                                    clear(if (remote.status == "declined") "Call declined." else if (remote.status == "missed") "No answer." else "Call ended.")
                                } else {
                                    _ui.value = _ui.value.copy(call = remote)
                                    if (remote.status == "active" && engine == null && !remote.incoming(uid)) join(remote, uid, epoch)
                                }
                            } else if (prior == null && _ui.value.call == null && remote?.status == "ringing" &&
                                remote.incoming(uid) && remote.id != suppressedCallId) {
                                CallAlerts.cancel(activity, remote.id)
                                _ui.value = CallUi(call = remote, incoming = true, name = remote.peerName(uid), camera = remote.video, speaker = remote.video)
                            }
                        }
                    } catch (e: CancellationException) { if (e !is TimeoutCancellationException) throw e; connectionFailure(uid) }
                    catch (_: Exception) { connectionFailure(uid) }
                }
                delay(if (_ui.value.call != null) 2_000 else if (pollingErrors > 0) 12_000 else 6_000)
            }
        }
    }
    private fun connectionFailure(uid: String) {
        pollingErrors++
        val call = _ui.value.call ?: return
        if (pollingErrors >= 3 || (call.status == "ringing" && System.currentTimeMillis() >= call.ringUntil)) {
            suppressedCallId = call.id
            clear("Call connection lost.")
            scope.launch { bestEffortEnd(call.id, uid) }
        }
    }

    fun start(peer: String, name: String, video: Boolean) {
        if (_ui.value.call != null || _ui.value.busy || auth.currentUser == null) return
        val uid = auth.currentUser?.uid ?: return
        val epoch = generation
        requestPermission(video) {
            if (!valid(epoch, uid) || _ui.value.call != null || _ui.value.busy) return@requestPermission
            _ui.value = CallUi(busy = true, name = name)
            scope.launch {
                try {
                    val call = parse(rpc("nativeStartCall", mapOf("peerUid" to peer, "type" to if (video) "video" else "audio")), uid)
                    if (!valid(epoch, uid)) { bestEffortEnd(call.id, uid); return@launch }
                    _ui.value = CallUi(call = call, incoming = false, name = call.peerName(uid), camera = video, speaker = video)
                    refresh()
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    if (valid(epoch, uid)) clear("Call request timed out.")
                } catch (e: Exception) { if (valid(epoch, uid)) clear(message(e)) }
            }
        }
    }
    fun accept() {
        val call = _ui.value.call ?: return
        val uid = auth.currentUser?.uid ?: return
        val epoch = generation
        if (!call.incoming(uid) || call.status != "ringing" || _ui.value.busy) return
        requestPermission(call.video) {
            if (!valid(epoch, uid) || _ui.value.call?.id != call.id || _ui.value.busy) return@requestPermission
            _ui.value = _ui.value.copy(busy = true, error = null)
            scope.launch {
                try {
                    val active = parse(rpc("nativeCallAction", mapOf("callId" to call.id, "action" to "accept")), uid)
                    if (!valid(epoch, uid)) { bestEffortEnd(active.id, uid); return@launch }
                    _ui.value = _ui.value.copy(call = active)
                    join(active, uid, epoch)
                } catch (e: CancellationException) {
                    if (e !is TimeoutCancellationException) throw e
                    if (valid(epoch, uid)) { clear("Call acceptance timed out."); bestEffortEnd(call.id, uid) }
                } catch (e: Exception) { if (valid(epoch, uid)) { clear(message(e)); bestEffortEnd(call.id, uid) } }
                finally { if (valid(epoch, uid)) _ui.value = _ui.value.copy(busy = false) }
            }
        }
    }
    fun end() {
        val call = _ui.value.call ?: return
        val uid = auth.currentUser?.uid ?: return
        val action = if (call.status == "ringing" && call.incoming(uid)) "decline" else "end"
        generation++
        val epoch = generation
        permittedAction = null
        suppressedCallId = call.id
        clear()
        scope.launch {
            try { rpc("nativeCallAction", mapOf("callId" to call.id, "action" to action)) }
            catch (e: CancellationException) { if (e !is TimeoutCancellationException) throw e; if (valid(epoch, uid)) clear("Call closed locally; server confirmation timed out.") }
            catch (_: Exception) { if (valid(epoch, uid)) clear("Call closed locally; server confirmation unavailable.") }
        }
    }
    private suspend fun bestEffortEnd(id: String, uid: String) {
        if (auth.currentUser?.uid != uid) return
        try { rpc("nativeCallAction", mapOf("callId" to id, "action" to "end")) }
        catch (e: CancellationException) { if (e !is TimeoutCancellationException) throw e }
        catch (_: Exception) { /* local media is already released; server expiry bounds the session */ }
    }

    private suspend fun join(call: NativeCall, uid: String, epoch: Int) {
        if (!valid(epoch, uid) || _ui.value.call?.id != call.id || engine != null) return
        if (!allowed(call.video)) { clear("Call permissions are missing."); bestEffortEnd(call.id, uid); return }
        _ui.value = _ui.value.copy(busy = true, connection = "Connecting media…")
        try {
            val token = rpc("nativeAgoraToken", mapOf("callId" to call.id))
            if (!valid(epoch, uid) || _ui.value.call?.id != call.id) return
            val applicationId = token["appId"] as? String ?: error("App ID unavailable")
            val channel = token["channel"] as? String ?: error("Channel unavailable")
            val account = token["account"] as? String ?: error("Account unavailable")
            val access = token["token"] as? String ?: error("Token unavailable")
            require(account == uid && applicationId.matches(Regex("[a-fA-F0-9]{32}")) && channel.matches(Regex("[A-Za-z0-9_-]{1,63}")))
            val handler = object : IRtcEngineEventHandler() {
                override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
                    scope.launch { if (valid(epoch, account) && _ui.value.call?.id == call.id) {
                        _ui.value = _ui.value.copy(joined = true, connection = "Waiting for other member…")
                    } }
                }
                override fun onUserJoined(uid: Int, elapsed: Int) {
                    scope.launch { if (valid(epoch, account) && _ui.value.call?.id == call.id)
                        _ui.value = _ui.value.copy(remoteUid = uid, connection = "Connected") }
                }
                override fun onUserOffline(uid: Int, reason: Int) {
                    scope.launch { if (valid(epoch, account) && _ui.value.remoteUid == uid)
                        _ui.value = _ui.value.copy(remoteUid = null, connection = "Other member disconnected") }
                }
                override fun onConnectionStateChanged(state: Int, reason: Int) {
                    scope.launch { if (valid(epoch, account) && _ui.value.call?.id == call.id) {
                        if (state == Constants.CONNECTION_STATE_RECONNECTING) _ui.value = _ui.value.copy(connection = "Reconnecting…")
                        if (state == Constants.CONNECTION_STATE_CONNECTED && _ui.value.joined)
                            _ui.value = _ui.value.copy(connection = if (_ui.value.remoteUid != null) "Connected" else "Waiting for other member…")
                        if (state == Constants.CONNECTION_STATE_FAILED) {
                            clear("Media connection failed."); bestEffortEnd(call.id, account)
                        }
                    } }
                }
                override fun onTokenPrivilegeWillExpire(token: String?) { renew(call, account, epoch) }
                override fun onRequestToken() { renew(call, account, epoch) }
            }
            val config = RtcEngineConfig().apply {
                mContext = activity.applicationContext
                mAppId = applicationId
                mEventHandler = handler
            }
            val rtc = RtcEngine.create(config)
            engine = rtc
            if (call.video) check(rtc.enableVideo() == 0) else rtc.disableVideo()
            rtc.setEnableSpeakerphone(call.video)
            val options = ChannelMediaOptions().apply {
                channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                publishMicrophoneTrack = true
                publishCameraTrack = call.video
                autoSubscribeAudio = true
                autoSubscribeVideo = call.video
            }
            check(rtc.joinChannelWithUserAccount(access, channel, account, options) == 0)
            joinTimer?.cancel()
            joinTimer = scope.launch {
                delay(20_000)
                if (valid(epoch, uid) && _ui.value.call?.id == call.id && !_ui.value.joined) {
                    clear("Unable to connect call media."); bestEffortEnd(call.id, uid)
                }
            }
        } catch (e: CancellationException) {
            if (e !is TimeoutCancellationException) throw e
            if (valid(epoch, uid)) { clear("Media connection timed out."); bestEffortEnd(call.id, uid) }
        } catch (e: Exception) { if (valid(epoch, uid)) { clear("Unable to connect Agora media."); bestEffortEnd(call.id, uid) } }
        finally { if (valid(epoch, uid)) _ui.value = _ui.value.copy(busy = false) }
    }
    private fun renew(call: NativeCall, uid: String, epoch: Int) {
        scope.launch {
            if (renewal || !valid(epoch, uid) || _ui.value.call?.id != call.id) return@launch
            renewal = true
            try {
                val token = rpc("nativeAgoraToken", mapOf("callId" to call.id))["token"] as? String ?: error("Token unavailable")
                if (valid(epoch, uid) && _ui.value.call?.id == call.id) check(engine?.renewToken(token) == 0)
            } catch (e: CancellationException) { if (e !is TimeoutCancellationException) throw e; if (valid(epoch, uid)) { clear("Call token expired."); bestEffortEnd(call.id, uid) } }
            catch (_: Exception) { if (valid(epoch, uid)) { clear("Call token renewal failed."); bestEffortEnd(call.id, uid) } }
            finally { renewal = false }
        }
    }

    fun toggleMute() {
        val next = !_ui.value.muted
        if (engine?.muteLocalAudioStream(next) == 0) _ui.value = _ui.value.copy(muted = next)
    }
    fun toggleSpeaker() {
        val next = !_ui.value.speaker
        if (engine?.setEnableSpeakerphone(next) == 0) _ui.value = _ui.value.copy(speaker = next)
    }
    fun toggleCamera() {
        val next = !_ui.value.camera
        if (_ui.value.call?.video == true && engine?.enableLocalVideo(next) == 0) _ui.value = _ui.value.copy(camera = next)
    }
    fun switchCamera() { if (_ui.value.camera) engine?.switchCamera() }
    fun bindLocal(view: SurfaceView) { engine?.setupLocalVideo(VideoCanvas(view, VideoCanvas.RENDER_MODE_HIDDEN, 0)) }
    fun bindRemote(view: SurfaceView, uid: Int) { engine?.setupRemoteVideo(VideoCanvas(view, VideoCanvas.RENDER_MODE_HIDDEN, uid)) }
    fun dismissError() { _ui.value = _ui.value.copy(error = null) }
    private fun clear(error: String? = null) {
        joinTimer?.cancel(); joinTimer = null
        val call = _ui.value.call
        if (call != null) CallAlerts.cancel(activity, call.id)
        val old = engine
        engine = null
        if (old != null) {
            runCatching { old.muteLocalAudioStream(true); old.enableLocalVideo(false); old.leaveChannel() }
            runCatching { RtcEngine.destroy() }
        }
        _ui.value = CallUi(error = error)
    }
    fun close() {
        auth.removeAuthStateListener(authListener)
        generation++
        clear()
        scope.cancel()
    }
}
