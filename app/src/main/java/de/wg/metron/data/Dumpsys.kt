// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import de.wg.metron.Debug
import de.wg.metron.core.checkin.CheckinParser
import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.DumpOutput
import de.wg.metron.data.shell.ShizukuBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface DumpResult {
    data class Success(val text: String, val source: DeepSource, val durationMs: Long) : DumpResult
    data class Failure(val reason: DumpFailure, val detail: String) : DumpResult
}

enum class DumpFailure { NO_ACCESS, REFUSED, SERVICE_ERROR, TIMEOUT, TOO_LARGE, IO }

interface DumpsysRunner {
    suspend fun batterystatsCheckin(): DumpResult
    /** `dumpsys batterystats --usage`: the charge per component, split by power state. */
    suspend fun batterystatsUsage(): DumpResult
}

/** Output of a command run in Metron's own process. */
sealed interface ProcessOutput {
    data class Completed(val text: String) : ProcessOutput
    data object TimedOut : ProcessOutput
    data object TooLarge : ProcessOutput
    data class Error(val detail: String) : ProcessOutput
}

/** Starts a fixed command; replaceable in tests. */
fun interface ProcessStarter {
    fun run(argv: List<String>, timeoutMs: Long, maxChars: Int): ProcessOutput
}

/** Runs a command with [ProcessBuilder]: no shell, stderr merged, output capped. */
object SystemProcessStarter : ProcessStarter {
    override fun run(argv: List<String>, timeoutMs: Long, maxChars: Int): ProcessOutput {
        val process = try {
            ProcessBuilder(argv).redirectErrorStream(true).start()
        } catch (e: IOException) {
            return ProcessOutput.Error(e.javaClass.simpleName)
        }
        runCatching { process.outputStream.close() }
        val out = StringBuilder()
        var tooLarge = false
        val reader = Thread {
            try {
                process.inputStream.bufferedReader().use { r ->
                    val buffer = CharArray(64 * 1024)
                    while (true) {
                        val n = r.read(buffer)
                        if (n < 0) break
                        if (out.length + n > maxChars) {
                            tooLarge = true
                            process.destroyForcibly()
                            break
                        }
                        out.appendRange(buffer, 0, n)
                    }
                }
            } catch (_: IOException) {
                // The process was stopped; the caller reports why.
            }
        }.apply {
            name = "metron-dumpsys"
            isDaemon = true
            start()
        }
        val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        if (!finished) {
            process.destroyForcibly()
            reader.join(1000)
            return ProcessOutput.TimedOut
        }
        reader.join(5000)
        return if (tooLarge) ProcessOutput.TooLarge else ProcessOutput.Completed(out.toString())
    }
}

/**
 * Gets `dumpsys batterystats --checkin` and `--usage`: first with the adb grant in Metron's own process, then
 * through Shizuku. Only these two fixed commands are ever run.
 */
class DefaultDumpsysRunner(
    @Suppress("unused") private val context: Context,
    private val access: AccessDetector,
    private val shizuku: ShizukuBridge,
    private val starter: ProcessStarter = SystemProcessStarter,
    private val clock: () -> Long = System::currentTimeMillis,
) : DumpsysRunner {

    override suspend fun batterystatsCheckin(): DumpResult = dump(CommandId.BATTERYSTATS_CHECKIN, ARGV)

    override suspend fun batterystatsUsage(): DumpResult = dump(CommandId.BATTERYSTATS_USAGE, USAGE_ARGV)

    private suspend fun dump(command: CommandId, argv: List<String>): DumpResult = withContext(Dispatchers.IO) {
        val start = clock()
        fetch(command, argv).also { note(command, it, clock() - start) }
    }

    /** The outcome of one command, never its output. */
    private fun note(command: CommandId, result: DumpResult, durationMs: Long) = when (result) {
        is DumpResult.Success -> Debug.log.info(
            "dumpsys", "cmd.end", "cmd" to command.name, "via" to result.source.name, "dur_ms" to durationMs,
            "result" to "ok", "chars" to result.text.length,
        )
        // Without access there is nothing that failed.
        is DumpResult.Failure -> if (result.reason == DumpFailure.NO_ACCESS) {
            Debug.log.debug("dumpsys", "cmd.skipped", "cmd" to command.name)
        } else {
            Debug.log.warn(
                "dumpsys", "cmd.failed", "cmd" to command.name, "dur_ms" to durationMs, "result" to result.reason.name,
                "detail" to result.detail,
            )
        }
    }

    private suspend fun fetch(command: CommandId, argv: List<String>): DumpResult {
        val state = access.current()
        return when {
            state.dumpGranted && state.batteryStatsGranted && state.crossUserGranted -> viaAdbGrant(argv)
            state.shizukuRunning && state.shizukuPermitted -> viaShizuku(command)
            else -> DumpResult.Failure(DumpFailure.NO_ACCESS, "no adb grant and no Shizuku")
        }
    }

    private fun viaAdbGrant(argv: List<String>): DumpResult {
        val start = clock()
        return when (val out = starter.run(argv, TIMEOUT_MS, CheckinParser.MAX_TOTAL_CHARS)) {
            is ProcessOutput.Completed -> judge(out.text, DeepSource.ADB_GRANT, clock() - start)
            ProcessOutput.TimedOut -> DumpResult.Failure(DumpFailure.TIMEOUT, "no answer within ${TIMEOUT_MS / 1000} s")
            ProcessOutput.TooLarge -> DumpResult.Failure(DumpFailure.TOO_LARGE, "more than ${CheckinParser.MAX_TOTAL_CHARS} characters")
            is ProcessOutput.Error -> DumpResult.Failure(DumpFailure.IO, out.detail)
        }
    }

    private suspend fun viaShizuku(command: CommandId): DumpResult {
        val start = clock()
        return when (val result = shizuku.run(command, timeoutMs = TIMEOUT_MS)) {
            is ShizukuBridge.RunResult.Success -> judge(result.output, DeepSource.SHIZUKU, clock() - start)
            is ShizukuBridge.RunResult.Error -> DumpResult.Failure(
                when (result.reason) {
                    ShizukuBridge.Failure.NOT_RUNNING, ShizukuBridge.Failure.NO_PERMISSION -> DumpFailure.NO_ACCESS
                    ShizukuBridge.Failure.TIMEOUT -> DumpFailure.TIMEOUT
                    ShizukuBridge.Failure.TOO_LARGE -> DumpFailure.TOO_LARGE
                    ShizukuBridge.Failure.BIND_FAILED, ShizukuBridge.Failure.TRANSPORT -> DumpFailure.IO
                },
                result.message,
            )
        }
    }

    private fun judge(text: String, source: DeepSource, durationMs: Long): DumpResult {
        DumpOutput.failure(text)?.let { reason ->
            return DumpResult.Failure(reason, text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(200))
        }
        if (text.startsWith("ERROR:")) return DumpResult.Failure(DumpFailure.IO, text.take(200))
        return DumpResult.Success(text, source, durationMs)
    }

    companion object {
        val ARGV = CommandId.BATTERYSTATS_CHECKIN.argv
        val USAGE_ARGV = CommandId.BATTERYSTATS_USAGE.argv
        const val TIMEOUT_MS = 20_000L
    }
}
