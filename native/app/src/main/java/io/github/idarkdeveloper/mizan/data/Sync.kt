package io.github.idarkdeveloper.mizan.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant

/** The account's document and the version the server gave it. */
data class Remote(val doc: JSONObject, val version: Long)

sealed class PutResult {
    data class Ok(val version: Long) : PutResult()
    /** Someone else saved first. */
    object Conflict : PutResult()
}

interface SyncTransport {
    suspend fun get(): Remote?
    suspend fun put(doc: JSONObject, version: Long?): PutResult
}

/** How a sync ended, in plain words. */
data class SyncOutcome(val ok: Boolean, val message: String)

private fun ids(doc: JSONObject, collection: String) = doc.getJSONObject("data").optJSONArray(collection)?.objects()?.associateBy { it.str("id") } ?: emptyMap()

/**
 * The last line of defence: a reason not to upload [merged] over [remote], or null. [changed] holds the register paths
 * that were changed on this phone; every other value in the account must come out exactly as it went in.
 */
fun uploadBlocker(merged: JSONObject, remote: JSONObject?, changed: Set<String>): String? {
    SyncCore.validateDoc(merged)?.let { return "the new data did not pass the check: $it" }
    if (remote == null) return null
    if (SyncCore.stable(merged.opt("gen")) != SyncCore.stable(remote.opt("gen"))) return "it would change the account's reset count"
    val data = merged.getJSONObject("data"); val theirs = remote.getJSONObject("data")
    for (k in theirs.keys()) if (!data.has(k)) return "\"$k\" would be lost"
    val deleted = merged.getJSONObject("deleted")
    for (c in SyncCore.COLLECTIONS) {
        val kept = ids(merged, c)
        for ((id, item) in ids(remote, c)) {
            if (deleted.has(id)) continue
            val now = kept[id] ?: return "an entry of $c would be lost"
            if (SyncCore.stable(now) != SyncCore.stable(item)) return "an entry of $c would be changed"
        }
    }
    val mine = SyncCore.registers(data); val account = SyncCore.registers(theirs)
    for (p in mine.keys + account.keys) {
        if (p in changed) continue
        // A stored null and no value at all mean the same (the web app's merge drops it too).
        if (SyncCore.stable(mine[p]) != SyncCore.stable(account[p])) return "\"$p\" would change although you did not change it"
    }
    val handled = SyncCore.MAP_REGS + SyncCore.COLLECTIONS + SyncCore.FIXED_REGS.map { it.substringBefore('.') } + "levels"
    for (k in theirs.keys().asSequence() + data.keys().asSequence()) if (k !in handled && SyncCore.stable(theirs.opt(k)) != SyncCore.stable(data.opt(k))) return "\"$k\" would be changed"
    data.optJSONObject("profile")?.let { p -> theirs.optJSONObject("profile")?.let { q ->
        for (k in q.keys().asSequence() + p.keys().asSequence()) if ("profile.$k" !in SyncCore.FIXED_REGS && SyncCore.stable(q.opt(k)) != SyncCore.stable(p.opt(k))) return "\"profile.$k\" would be changed"
    } }
    val levels = data.getJSONObject("levels"); val their = theirs.getJSONObject("levels")
    for (k in their.keys()) if (levels.optInt(k, -1) < their.getInt(k)) return "a level would go down"
    return null
}

/** How many things differ between the account's document and the one about to replace it. */
private fun countChanges(merged: JSONObject, remote: JSONObject?): Int {
    val mine = merged.getJSONObject("data"); val theirs = remote?.getJSONObject("data") ?: JSONObject()
    val a = SyncCore.registers(mine); val b = SyncCore.registers(theirs)
    var n = (a.keys + b.keys).count { SyncCore.stable(a[it]) != SyncCore.stable(b[it]) }
    for (c in SyncCore.COLLECTIONS) {
        val x = ids(merged, c).keys; val y = remote?.let { ids(it, c).keys } ?: emptySet()
        n += (x - y).size + (y - x).size
    }
    val levels = mine.optJSONObject("levels") ?: JSONObject()
    for (k in levels.keys()) if (levels.optInt(k) != theirs.optJSONObject("levels")?.optInt(k, -1)) n++
    return n
}

/**
 * One two-way sync, with the web app's rules (run() in sync.js): download, check, merge, back up, upload only if the
 * account still has the version that was downloaded, then take the result into the phone. Call it on the main thread:
 * between building the merge and saving, the only waits are the download and the upload.
 */
class Sync(private val store: Store, private val connect: suspend () -> SyncTransport, private val clock: () -> Instant = Instant::now) {
    private val state = SyncState(store.syncDir)

    /** Stamp what has changed since the last sync, without touching the network (when the app goes to the background). */
    fun note() {
        store.reload()
        noteChanges(store, state, SyncCore.iso(clock().toEpochMilli()))
    }

    suspend fun run(): SyncOutcome = lock.withLock {
        val epoch = store.epoch
        val outcome = try { attempt(epoch) } catch (e: CancellationException) { throw e } catch (e: Cloud.Failed) {
            SyncOutcome(false, e.message ?: "Something went wrong. Nothing was changed.")
        } catch (e: Exception) { SyncOutcome(false, "Something went wrong, so nothing was changed.") }
        if (store.epoch == epoch) store.noteSync(outcome.message, if (outcome.ok) clock().toEpochMilli() else null)
        outcome
    }

    private suspend fun attempt(epoch: Int): SyncOutcome {
        val signedOut = SyncOutcome(false, "You are not signed in, so nothing was uploaded.")
        if (store.email.isEmpty() || store.refreshToken.isEmpty()) return signedOut
        val owner = state.load().owner
        if (owner.isNotEmpty() && owner != store.email)
            return SyncOutcome(false, "This phone holds data from another account ($owner), so nothing was synced. Delete everything in Profile first.")
        val transport = connect()
        repeat(3) {
            val remote = transport.get()
            if (store.epoch != epoch) return signedOut
            var d = state.load()
            val base = d.base
            if (remote != null) SyncCore.validateDoc(remote.doc)?.let { return SyncOutcome(false, "Your account's data could not be read ($it). Nothing was changed.") }
            if (remote == null && base != null)
                return SyncOutcome(false, "Your account has no saved data any more, so nothing was uploaded. Sign out and sign in again to start over.")
            if (remote != null && base != null && (remote.doc.optLong("gen") < base.optLong("gen") || remote.version < d.version))
                return SyncOutcome(false, "Your account's data was replaced since the last sync, so nothing was changed. Sign out and sign in again.")

            val now = SyncCore.iso(clock().toEpochMilli())
            store.reload()
            d = noteChanges(store, state, now)
            val built = store.exportSync()
            val removed = store.removedPaths
            val local = buildLocal(d, built, remote?.doc)
            val merged = SyncCore.merge(local.doc, remote?.doc, now).doc
            val upload = remote == null || (local.contributes && SyncCore.stable(merged) != SyncCore.stable(remote.doc))
            var version = remote?.version ?: 0L
            var uploaded = 0
            if (upload) {
                uploadBlocker(merged, remote?.doc, d.pending.keys)?.let { return SyncOutcome(false, "Nothing was uploaded, to be safe: $it.") }
                uploaded = countChanges(merged, remote?.doc)
                if (remote != null) state.backup("backup", remote.doc.toString(), now)     // before anything is overwritten
                d.sent = SyncCore.COLLECTIONS.flatMapTo(LinkedHashSet()) { ids(merged, it).keys }
                state.save(d)
                when (val put = transport.put(merged, remote?.version)) {
                    is PutResult.Conflict -> return@repeat     // someone saved first: download, merge, try again
                    is PutResult.Ok -> version = put.version
                }
                if (store.epoch != epoch) return signedOut
            }
            store.reload()
            val reset = base != null && remote != null && remote.doc.optLong("gen") > base.optLong("gen")
            if (reset || base == null) state.backup("phone", store.export(), now)
            val (snap, snapIds) = applyMerged(store, merged, built, reset)
            state.save(SyncState.Data(store.email, version, if (upload) merged else remote!!.doc, snap, snapIds))
            store.consumeRemoved(removed)
            noteChanges(store, state, SyncCore.iso(clock().toEpochMilli()))      // what you changed while this was running
            return SyncOutcome(true, when { uploaded == 0 -> "Up to date"; uploaded == 1 -> "Uploaded 1 change"; else -> "Uploaded $uploaded changes" })
        }
        return SyncOutcome(false, "Another device kept saving at the same time. Your changes are kept here; try again.")
    }

    companion object {
        /** One sync or import at a time in the whole app (they share the sign-in token and the state file). */
        val lock = Mutex()
        private val scope: CoroutineScope by lazy { MainScope() }     // outlives the screen: a sync may run after you leave
        private var waiting: Job? = null

        /** The engine for the signed-in account. Refreshing the sign-in happens inside the run, under [lock]. */
        fun forAccount(store: Store, cloud: Cloud) = Sync(store, { CloudTransport(cloud, freshAccess(store, cloud)) })

        /** A new access token; keeps the new refresh token unless you signed out meanwhile. */
        suspend fun freshAccess(store: Store, cloud: Cloud): String {
            val epoch = store.epoch
            val s = cloud.refresh(store.refreshToken)
            if (store.epoch != epoch) throw Cloud.Failed("You are not signed in, so nothing was uploaded.")
            store.signedIn(store.email, s.refresh)
            return s.access
        }

        /** End on the server what you signed out of here. What can't be reached now is tried again when the app is opened. */
        suspend fun endSignIns(store: Store, cloud: Cloud) = lock.withLock {
            for (token in store.endingTokens) {
                val left = cloud.endSession(token)
                store.endingTokens = store.endingTokens - token + setOfNotNull(left)
            }
        }
        fun endSignInsSoon(store: Store, cloud: Cloud) { if (cloud.available && store.endingTokens.isNotEmpty()) scope.launch { endSignIns(store, cloud) } }

        /** Sync a moment from now; asking again before it starts only puts it off. */
        fun schedule(sync: Sync, delayMillis: Long, done: () -> Unit = {}) {
            waiting?.cancel()
            waiting = scope.launch { delay(delayMillis); withContext(NonCancellable) { sync.run(); done() } }
        }
    }
}
