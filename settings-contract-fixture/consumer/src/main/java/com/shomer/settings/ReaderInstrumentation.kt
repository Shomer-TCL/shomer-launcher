package com.shomer.settings

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Runs only in the standalone disposable test APK. No Settings UI or privileged APIs. */
class ReaderInstrumentation : Instrumentation() {
    private var mode = ""
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        mode = arguments?.getString("mode").orEmpty()
        start()
    }

    override fun onStart() {
        val result = Bundle()
        val lines = mutableListOf<String>()
        try {
            val c = targetContext
            check(c.packageName == "com.shomer.settings.cifixture")
            val perm = "com.shomer.store.permission.READ_PARENTAL_STATE"
            val store = "com.shomer.store"
            val restricted = setOf("com.example.one", "com.example.two")
            fun read() = StoreControls.read(c)
            lines += "PROCESS_PID=" + android.os.Process.myPid()
            fun setFixture(value: String) {
                val change = CountDownLatch(1)
                val observer = StoreControls.observe(c) { change.countDown() }
                checkNotNull(observer)
                try {
                    c.sendBroadcast(Intent("com.shomer.ci.SETTINGS_CONTRACT_FIXTURE")
                        .setClassName(store, "com.shomer.store.FixtureStateReceiver").putExtra("mode", value))
                    check(change.await(8, TimeUnit.SECONDS)) { "observer did not refresh for $value" }
                } finally {
                    StoreControls.unobserve(c, observer)
                }
            }
            when (mode) {
                "absent" -> {
                    check(read() == StorePolicy.Absent)
                    lines += "PASS genuine absent provider/package"
                }
                "legacy" -> {
                    check(read() == StorePolicy.Legacy)
                    lines += "PASS genuine v4 legacy provider absence"
                }
                "modernmissing" -> {
                    check(read() == StorePolicy.Unavailable(emptySet()))
                    lines += "PASS v5 missing provider is unavailable, not off"
                }
                "denied" -> {
                    check(c.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED)
                    check(c.packageManager.checkSignatures(c.packageName, store) != PackageManager.SIGNATURE_MATCH)
                    check(read() == StorePolicy.Unavailable(emptySet()))
                    lines += "PASS wrong-signer denial is unavailable, not off"
                }
                "seedactive" -> {
                    setFixture("blocked")
                    val active = read()
                    check(active is StorePolicy.Known && active.enabled && active.blocked == restricted && active.revision > 0L)
                    check(StoreControls.lastKnownBlocked() == restricted)
                    check(java.io.File(c.filesDir, "ordinary_store_state.cache").length() in 1L..513000L)
                    lines += "PASS active trusted checkpoint written"
                }
                "retained" -> {
                    check(read() == StorePolicy.Unavailable(restricted))
                    check(StoreControls.lastKnownBlocked() == restricted)
                    lines += "PASS process-restored known restrictions during unavailable producer"
                }
                "off-after-restart" -> {
                    val off = read()
                    check(off is StorePolicy.Known && !off.enabled && off.blocked == restricted)
                    check(StoreControls.lastKnownBlocked().isEmpty())
                    lines += "PASS explicit valid off after restart clears durable effective restrictions"
                }
                "retained-off" -> {
                    check(read() == StorePolicy.Unavailable(emptySet()))
                    check(StoreControls.lastKnownBlocked().isEmpty())
                    lines += "PASS process-restored explicit off checkpoint remains empty with unavailable warning"
                }
                "corrupt", "oversize" -> {
                    // Only this standalone fixture's own app-private cache is modified.
                    val file = java.io.File(c.filesDir, "ordinary_store_state.cache")
                    file.writeBytes(if (mode == "oversize") ByteArray(513001) else byteArrayOf(0xC3.toByte(), 0x28))
                    lines += "PASS synthetic cache corruption staged for next process"
                }
                "cold-corrupt" -> {
                    check(read() == StorePolicy.Unavailable(emptySet()))
                    check(StoreControls.lastKnownBlocked().isEmpty())
                    lines += "PASS malformed/oversize cache warns without fabricating restrictions"
                }
                "provider" -> {
                    check(c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED)
                    check(c.packageManager.checkSignatures(c.packageName, store) == PackageManager.SIGNATURE_MATCH)
                    check(read() == StorePolicy.Known(false, emptySet(), 0))
                    lines += "PASS exact permission, signer, canonical off row"

                    setFixture("blocked")
                    check(read() == StorePolicy.Known(true, restricted, 1))
                    check(StoreControls.lastKnownBlocked() == restricted)
                    lines += "PASS real ContentObserver notification and exact blocked set"
                    for (bad in listOf("error", "null", "malformed", "wrongtype", "multiple",
                        "duplicate", "stale", "same-revision-conflict")) {
                        setFixture(bad)
                        val state = read()
                        check(state == StorePolicy.Unavailable(restricted)) { "$bad incorrectly replaced known restrictions: $state" }
                        check(state.blockedOrNull() == null && StoreControls.lastKnownBlocked() == restricted)
                        lines += "PASS $bad retains last known blocked set"
                    }
                    setFixture("off")
                    val off = read()
                    check(off is StorePolicy.Known && !off.enabled && off.blocked == restricted && off.revision > 1)
                    check(off.blockedOrNull() == emptySet<String>() && StoreControls.lastKnownBlocked().isEmpty())
                    lines += "PASS explicit durable off clears effective restrictions only"

                    // Probe exact production memory class on Android, independent of PM
                    // process-kill behavior when an Android signature permission owner exits.
                    // Actual absent and legacy query outcomes are tested on-device in the other modes.
                    for ((name, lost) in listOf("Absent" to StorePolicy.Absent, "Legacy" to StorePolicy.Legacy)) {
                        val memory = StorePolicyMemory()
                        val previous = StorePolicy.Known(true, restricted, 1)
                        check(memory.finish(memory.begin(), previous, "modern-install") == previous)
                        val after = memory.finish(memory.begin(), lost)
                        check(after == StorePolicy.Unavailable(restricted)) { "known modern active -> $name erased restrictions: $after" }
                        check(memory.currentlyBlocked() == restricted && after.blockedOrNull() == null)
                        lines += "PASS known modern active -> $name retains restrictions"
                        val explicitOff = StorePolicy.Known(false, restricted, 2)
                        check(memory.finish(memory.begin(), explicitOff, "modern-install") == explicitOff)
                        check(memory.finish(memory.begin(), lost) == StorePolicy.Unavailable(emptySet()))
                    }
                    val firstFailure = StorePolicyMemory()
                    check(firstFailure.finish(firstFailure.begin(), StorePolicy.Absent) == StorePolicy.Absent)
                    check(firstFailure.finish(firstFailure.begin(), StorePolicy.Legacy) == StorePolicy.Legacy)
                    check(firstFailure.finish(firstFailure.begin(), StorePolicy.Unavailable(emptySet()), modernProducer = true) is StorePolicy.Unavailable)
                    check(firstFailure.finish(firstFailure.begin(), StorePolicy.Absent) == StorePolicy.Unavailable(emptySet()))
                    check(firstFailure.finish(firstFailure.begin(), StorePolicy.Legacy) == StorePolicy.Unavailable(emptySet()))
                    lines += "PASS modern producer seen before valid read never becomes legacy; explicit off alone clears effective set"
                }
                else -> error("Unknown test mode")
            }
            result.putString("stream", lines.joinToString("\n", postfix = "\n"))
            finish(Activity.RESULT_OK, result)
        } catch (t: Throwable) {
            result.putString("stream", lines.joinToString("\n", postfix = "\n") +
                "FAIL ordinary Settings fixture $mode: ${t::class.java.simpleName}: ${t.message}\n")
            finish(Activity.RESULT_CANCELED, result)
        }
    }
}
