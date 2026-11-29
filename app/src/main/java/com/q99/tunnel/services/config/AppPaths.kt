package com.q99.tunnel.services.config

import android.content.Context
import java.io.File

class AppPaths(context: Context) {
    val nativeLibDir: File = File(context.applicationInfo.nativeLibraryDir)
    val filesDir: File = context.filesDir
    val runtimeDir: File = File(filesDir, "runtime").apply { mkdirs() }
    val aetherDir: File = File(filesDir, "aether").apply { mkdirs() }
    val torDataDir: File = File(filesDir, "tor-state").apply { mkdirs() }

    val aetherExe: File = File(nativeLibDir, "libaether.so")
    val psiphonExe: File = File(nativeLibDir, "libpsiphon-tunnel-core.so")
    val torExe: File = File(nativeLibDir, "libtor.so")
    val lyrebirdExe: File = File(nativeLibDir, "liblyrebird.so")
}
