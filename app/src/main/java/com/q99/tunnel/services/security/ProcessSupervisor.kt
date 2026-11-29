package com.q99.tunnel.services.security

import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class ProcessSupervisor {
    private val processes = CopyOnWriteArrayList<Process>()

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
    }

    fun stopAll() {
        val snapshot = processes.toList()
        processes.clear()
        snapshot.forEach { killGracefully(it) }
    }

    fun isRunning(proc: Process?): Boolean {
        if (proc == null) return false
        return try {
            proc.isAlive
        } catch (_: Exception) {
            false
        }
    }

    private fun cleanupExited() {
        processes.removeAll { !isRunning(it) }
    }

    private fun killGracefully(proc: Process) {
        try {
            if (proc.isAlive) {
                proc.destroy()
                if (!proc.waitFor(900, TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                    proc.waitFor(700, TimeUnit.MILLISECONDS)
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
