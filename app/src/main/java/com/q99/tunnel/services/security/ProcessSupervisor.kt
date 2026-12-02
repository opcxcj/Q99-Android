package com.q99.tunnel.services.security

import android.os.Process as AndroidProcess
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class ProcessSupervisor(private val pidFile: File? = null) {
    private val processes = CopyOnWriteArrayList<Process>()
    private val pidRegex = Regex("""pid=(\d+)""")

    fun cleanupRecordedOrphans() {
        val file = pidFile ?: return
        if (!file.exists()) return
        try {
            val pids = file.readLines().mapNotNull { it.trim().toIntOrNull() }
            pids.forEach { pid ->
                if (pid > 0 && pid != AndroidProcess.myPid()) {
                    try {
                        AndroidProcess.killProcess(pid)
                    } catch (_: Exception) {
                    }
                }
            }
            file.delete()
        } catch (_: Exception) {
        }
    }

    fun startManaged(
        exeFile: File,
        args: List<String>,
        workingDir: File,
        onOutput: (String) -> Unit,
        envVars: Map<String, String> = emptyMap()
    ): Process {
        require(exeFile.exists()) { "Missing core binary: ${exeFile.name}" }
        cleanupExited()

        val cmd = ArrayList<String>(1 + args.size).apply {
            add(exeFile.absolutePath)
            addAll(args)
        }

        val pb = ProcessBuilder(cmd)
            .directory(workingDir)
            .redirectErrorStream(true)

        pb.environment().putAll(envVars)

        val proc = pb.start()
        processes.add(proc)
        recordActivePids()

        thread(isDaemon = true, name = "q99-log-${exeFile.name}") {
            try {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        if (line.isNotBlank()) onOutput(line)
                    }
                }
            } catch (_: Exception) {
            }
        }

        return proc
    }

    fun stopProcess(proc: Process?) {
        if (proc == null) return
        processes.remove(proc)
        killGracefully(proc)
        recordActivePids()
    }

    fun stopAll() {
        val snapshot = processes.toList()
        processes.clear()
        snapshot.forEach { killGracefully(it) }
        try {
            pidFile?.delete()
        } catch (_: Exception) {
        }
    }

    fun isRunning(proc: Process?): Boolean {
        if (proc == null) return false
        return try {
            proc.isAlive
        } catch (_: Exception) {
            false
        }
    }

    private fun extractPid(proc: Process): Int? {
        try {
            val method = Process::class.java.getMethod("pid")
            val v = method.invoke(proc) as? Long
            if (v != null && v > 0) return v.toInt()
        } catch (_: Exception) {
        }
        return pidRegex.find(proc.toString())?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun recordActivePids() {
        val file = pidFile ?: return
        try {
            val pids = processes.mapNotNull { extractPid(it) }
            if (pids.isEmpty()) {
                file.delete()
            } else {
                file.parentFile?.mkdirs()
                file.writeText(pids.joinToString("\n"))
            }
        } catch (_: Exception) {
        }
    }

    private fun cleanupExited() {
        processes.removeAll { !isRunning(it) }
    }

    private fun killGracefully(proc: Process) {
        try {
            if (proc.isAlive) {
                proc.destroy()
                if (!proc.waitFor(700, TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                    proc.waitFor(500, TimeUnit.MILLISECONDS)
                }
            }
        } catch (_: Exception) {
            try {
                proc.destroyForcibly()
            } catch (_: Exception) {
            }
        }
    }
}
