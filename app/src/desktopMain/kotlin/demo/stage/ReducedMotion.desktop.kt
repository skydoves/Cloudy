/*
 * Designed and developed by 2022 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package demo.stage

import java.io.IOException
import java.util.concurrent.TimeUnit

private val reducedMotion by lazy {
  desktopReducesMotion(System.getProperty("os.name"), ::readPreference)
}

internal actual fun reducesMotion(): Boolean = reducedMotion

internal fun desktopReducesMotion(os: String, read: (List<String>) -> String?): Boolean = when {
  os.startsWith("Mac") ->
    read(listOf("/usr/bin/defaults", "read", "com.apple.universalaccess", "reduceMotion")) == "1"

  os == "Linux" -> {
    val key = listOf("org.gnome.desktop.interface", "enable-animations")
    read(listOf("/usr/bin/gsettings", "get") + key) == "false"
  }

  os.startsWith("Windows") -> {
    val root = System.getenv("SystemRoot") ?: "C:/Windows"
    val shell = """$root\System32\WindowsPowerShell\v1.0\powershell.exe"""
    val query = "Add-Type -AssemblyName PresentationFramework; " +
      "[System.Windows.SystemParameters]::ClientAreaAnimation"
    read(listOf(shell, "-NoProfile", "-NonInteractive", "-Command", query)) == "False"
  }

  else -> false
}

private fun readPreference(command: List<String>): String? = try {
  val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
  try {
    if (process.waitFor(1, TimeUnit.SECONDS) && process.exitValue() == 0) {
      process.inputStream.bufferedReader().use { it.readLine()?.trim() }
    } else {
      null
    }
  } finally {
    if (process.isAlive) process.destroyForcibly()
  }
} catch (_: IOException) {
  null
} catch (_: SecurityException) {
  null
} catch (_: InterruptedException) {
  Thread.currentThread().interrupt()
  null
}
