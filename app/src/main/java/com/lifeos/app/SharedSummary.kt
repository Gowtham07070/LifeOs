package com.lifeos.app

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException

/** One shared task waiting on this person, with the single next step the design shows for it. */
internal data class SharedNeed(val connection: CloudConnection, val task: CloudTask, val friend: String?, val actionLabel: String, val nextState: String) {
    /** Identifies this particular step, so a queued step stays hidden while the task's next step can still show. */
    val stepKey: String get() = task.id + ":" + nextState
}

internal data class SharedSummary(val signedIn: Boolean, val needs: List<SharedNeed>, val requests: Int, val uid: String? = null) {
    /** What the Tasks tab, the Shared chip and the Home card count: tasks and friend requests waiting on you. */
    val count: Int get() = needs.size + requests

    companion object { val Empty = SharedSummary(signedIn = false, needs = emptyList(), requests = 0) }
}

/**
 * The next step for a shared task, if it is this person's to take; null when it waits on the friend.
 * These are the same forward steps the Shared page offers; declining, cancelling and asking for
 * changes stay on that page, where the whole task is in view.
 */
internal fun nextStepFor(uid: String, t: CloudTask): Pair<String, String>? = when {
    t.assignee == uid && t.state == "ASSIGNED" -> "Accept" to "ACCEPTED"
    t.assignee == uid && t.state == "ACCEPTED" -> "Start" to "IN_PROGRESS"
    t.assignee == uid && t.state == "IN_PROGRESS" -> "Submit" to "SUBMITTED"
    t.owner == uid && t.state == "SUBMITTED" -> "Approve" to "COMPLETED"
    else -> null
}

private const val MaxConnectionsRead = 10

/**
 * Reads, from the server, the shared tasks that need this person. Shared tasks are never cached on
 * the device (see CloudCollab), so this runs each time the app comes to the front while signed in.
 * Failures keep the last result instead of showing an error, because this only feeds counts.
 */
internal class SharedSummaryLoader(private val app: FirebaseApp, private val uid: String) {
    private val collab = CloudCollab(app, uid)
    private val names = mutableMapOf<String, String?>()

    suspend fun load(): SharedSummary {
        val connections = collab.connections()
        val requests = connections.count { it.status == "PENDING" && it.recipient == uid }
        val needs = connections.filter { it.status == "ACCEPTED" }.take(MaxConnectionsRead).flatMap { c ->
            val friend = c.other(uid)
            val name = names.getOrPut(friend) { runCatching { collab.displayName(friend) }.getOrNull() }
            collab.tasks(c).mapNotNull { t -> nextStepFor(uid, t)?.let { (label, next) -> SharedNeed(c, t, name, label, next) } }
        }.sortedBy { it.task.due ?: "9999-12-31" }
        return SharedSummary(signedIn = true, needs = needs, requests = requests, uid = uid)
    }
}

/** Live summary for Home and the Tasks tab. [refreshKey] forces a reload after a change. */
@Composable internal fun rememberSharedSummary(refreshKey: Int = 0): State<SharedSummary> {
    val context = LocalContext.current
    val app = remember { FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME } }
    val auth = remember(app) { app?.let { FirebaseAuth.getInstance(it) } }
    var uid by remember(auth) { mutableStateOf(auth?.currentUser?.uid) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }
    val state = remember { mutableStateOf(SharedSummary.Empty) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current = uid
    LaunchedEffect(app, current, refreshKey) {
        if (app == null || current == null) { state.value = SharedSummary.Empty; return@LaunchedEffect }
        if (state.value.uid != current) state.value = SharedSummary(signedIn = true, needs = emptyList(), requests = 0, uid = current)
        val loader = SharedSummaryLoader(app, current)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            try { state.value = loader.load() } catch (e: CancellationException) { throw e } catch (_: Exception) { /* keep the last counts */ }
        }
    }
    return state
}

/**
 * Queues the next step of a shared task through the same encrypted queue the Shared page uses.
 * The queue encrypts with the device keystore, so call this off the main thread.
 */
internal fun queueSharedStep(context: Context, uid: String, need: SharedNeed) {
    val queue = SharedTaskQueue(context.applicationContext, uid)
    queue.transition(need.connection, need.task, need.nextState)
    queue.schedule()
}
