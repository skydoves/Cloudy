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
package com.skydoves.cloudy.test

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.Description
import org.junit.runner.Result
import org.junit.runner.notification.RunListener

/**
 * Keeps "isn't responding" dialogs about other apps off the screen while the device tests run. On a slow
 * emulator the launcher can hang while the device boots. Its dialog then covers the center of the screen until
 * somebody closes it, and a test that reads the screen fails, or passes for the wrong reason.
 *
 * It runs once before all tests of a run and is registered in META-INF/services, so no test has to name it.
 *
 * The setting it changes gets its old value back after the run. If the process of the tests dies before that,
 * the device keeps the new value. `adb shell settings delete global hide_error_dialogs` restores the default.
 */
public class HangingAppDialogs : RunListener() {

  private var before: String? = null

  override fun testRunStarted(description: Description) {
    before = shell("settings get global $SETTING").trim()
    shell("settings put global $SETTING 1")
    try {
      closeDialogs()
    } catch (e: IllegalStateException) {
      // JUnit reports the failure, and does not call a listener again that threw something.
      restoreSetting()
      throw e
    }
  }

  override fun testRunFinished(result: Result): Unit = restoreSetting()

  private fun closeDialogs() {
    // The setting does not close a dialog that is already there. Ending the app that it is about does.
    val hanging = hangingProcesses()
    val own = InstrumentationRegistry.getInstrumentation().run {
      setOf(context.packageName, targetContext.packageName)
    }
    for (process in hanging) {
      check(own.none { process == it || process.startsWith("$it:") }) {
        "$process, which runs these tests, is not responding"
      }
      val app = checkNotNull(packageOf(process)) { "no app runs as $process, which hangs" }
      shell("am force-stop $app")
      Log.w(TAG, "$process was not responding, so $app was closed")
    }
    val deadline = SystemClock.uptimeMillis() + CLOSE_MS
    while (hangingProcesses().any { it in hanging }) {
      check(SystemClock.uptimeMillis() < deadline) { "the dialog about $hanging does not close" }
      SystemClock.sleep(200)
    }
  }

  private fun restoreSetting() {
    val before = before ?: return
    shell(
      if (before == "null") {
        "settings delete global $SETTING"
      } else {
        "settings put global $SETTING $before"
      },
    )
  }

  /** The processes that a dialog on the screen is about. More can follow the name, such as `)/@0x67aebcb`. */
  private fun hangingProcesses(): Set<String> = Regex("Application Not Responding: ([\\w.:]+)")
    .findAll(shell("dumpsys window windows")).map { it.groupValues[1] }.toSet()

  /**
   * A process can have a longer name than its app, such as `com.google.android.gms.persistent`. A name without
   * a dot is not looked up: `android` is the system itself.
   */
  private fun packageOf(process: String): String? =
    generateSequence(process.substringBefore(':')) { it.substringBeforeLast('.', "") }
      .takeWhile { '.' in it }
      .firstOrNull { shell("pm path $it").startsWith("package:") }

  private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
    InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
  ).use { it.readBytes().decodeToString() }

  private companion object {
    const val TAG = "HangingAppDialogs"
    const val SETTING = "hide_error_dialogs"
    const val CLOSE_MS = 10_000L
  }
}
