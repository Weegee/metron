// SPDX-License-Identifier: GPL-3.0-only
// Adapted from BatStats (https://github.com/mlm-games/batstats), file app/src/main/java/app/batstats/battery/shizuku/ShellUserService.kt at commit 75f9b62,
// licensed GPL-3.0. Changes for Metron: package, runs only a CommandId by number instead of shell text (no sh -c), with a checked package name and UID, pipe transaction only, output cap, thread name metron-shell.
package de.wg.metron.data.shell

import android.os.Binder
import android.os.Parcel
import android.os.ParcelFileDescriptor
import java.util.concurrent.TimeUnit

/** Runs in the Shizuku helper process with shell rights. */
class ShellUserService : Binder() {

    companion object {
        /**
         * Data: command number (int), package name or null (string), UID (int), timeout in ms (long), write end of a
         * pipe. Reply: 1 accepted, 0 refused.
         */
        const val TRANSACTION_RUN_PIPE = 2

        /** Shizuku's own number for a plain Binder; 16777114 is its number in an AIDL file, which adds 1. */
        const val TRANSACTION_DESTROY = 16777115

        const val UNKNOWN_COMMAND = "ERROR:unknown command"

        private const val DEFAULT_TIMEOUT_MS = 20_000L
        private const val COPY_BUFFER_BYTES = 64 * 1024
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        return when (code) {
            TRANSACTION_RUN_PIPE -> {
                val command = CommandId.fromOrdinal(data.readInt())
                val packageName = data.readString()
                val uid = data.readInt()
                val argv = command?.argvFor(packageName?.let { ShellTarget(it, uid) })
                val timeoutMs = data.readLong().takeIf { it > 0 } ?: DEFAULT_TIMEOUT_MS
                val pfd = try {
                    ParcelFileDescriptor.CREATOR.createFromParcel(data)
                } catch (_: Throwable) {
                    null
                }
                if (pfd == null) {
                    reply?.writeInt(0)
                } else {
                    reply?.writeInt(1)
                    streamCommand(argv, pfd, timeoutMs)
                }
                true
            }

            TRANSACTION_DESTROY -> {
                destroy()
                true
            }

            else -> super.onTransact(code, data, reply, flags)
        }
    }

    private fun streamCommand(argv: List<String>?, pfd: ParcelFileDescriptor, timeoutMs: Long) {
        val worker = Thread {
            val sink = ParcelFileDescriptor.AutoCloseOutputStream(pfd)
            var process: Process? = null
            var watchdog: Thread? = null
            try {
                if (argv == null) {
                    sink.write(UNKNOWN_COMMAND.toByteArray())
                    return@Thread
                }
                val p = ProcessBuilder(argv)
                    .redirectErrorStream(true)
                    .start()
                process = p
                runCatching { p.outputStream.close() }

                watchdog = Thread {
                    try {
                        if (!p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) p.destroyForcibly()
                    } catch (_: InterruptedException) {
                    }
                }.apply {
                    isDaemon = true
                    start()
                }

                val buffer = ByteArray(COPY_BUFFER_BYTES)
                val source = p.inputStream
                while (true) {
                    val read = source.read(buffer)
                    if (read < 0) break
                    sink.write(buffer, 0, read)
                }
                sink.flush()
            } catch (t: Throwable) {
                runCatching {
                    sink.write("ERROR:${t.javaClass.simpleName}".toByteArray())
                }
            } finally {
                watchdog?.interrupt()
                runCatching { process?.destroy() }
                runCatching { sink.close() }
            }
        }
        worker.isDaemon = true
        worker.name = "metron-shell"
        worker.start()
    }

    private fun destroy() {
        Thread {
            runCatching { Thread.sleep(100) }
            Runtime.getRuntime().halt(0)
        }.apply { isDaemon = true }.start()
    }
}
