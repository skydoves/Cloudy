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
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Keeps the list of shader operations in the skill equal to what the library declares. */
class DslReferenceTest {
  private val root = File(System.getProperty("cloudy.root"))
  private val page = root.resolve("skills/cloudy/references/shader-dsl.md")
  private val block = Regex("(?s)(?<=```text\n).*?(?=```\n)")

  @Test
  fun listsEveryOperation() {
    val text = page.readText()
    val expected = operations()
    if (System.getProperty("cloudy.updateSkills") != null) {
      page.writeText(text.replace(block) { expected })
    } else {
      assertEquals(
        expected,
        block.find(text)?.value,
        "run :skills-check:desktopTest -PupdateSkills",
      )
    }
  }

  private class Function(
    val receiver: String?,
    val name: String,
    val parameters: List<String>,
    val result: String,
  )

  private fun operations(): String {
    val comment = Regex("(?s)/\\*.*?\\*/|//[^\n]*")
    val source = listOf("ShaderValues.kt", "TraceContext.kt").joinToString("\n") {
      root.resolve("cloudy/src/commonMain/kotlin/com/skydoves/cloudy/edsl/$it").readText()
    }.replace(comment, "")

    val receiver = "(?:(\\w+)\\.)?"
    val signature = "(?m)^public (operator |infix )?fun $receiver(\\w+)\\(([^)]*)\\)(?:: (\\w+))?"
    val functions = Regex(signature).findAll(source)
      .map { match ->
        val (_, receiver, name, parameters, result) = match.destructured
        val types = parameters.split(",").filter { it.isNotBlank() }
          .map { it.substringAfter(":").trim() }
        match.groupValues[1].isNotEmpty() to
          Function(receiver.ifEmpty { null }, name, types, result)
      }
      .toList()
    val lines = mutableListOf<String>()

    for ((name, group) in functions.filter { it.first }.map { it.second }.groupBy { it.name }) {
      val symbol = symbols[name] ?: name
      lines += group.joinToString(", ", prefix = "$symbol: ") { f ->
        val operand = f.parameters.singleOrNull()
        if (operand == null) "$symbol${f.receiver}" else "${f.receiver} $symbol $operand"
      }
    }
    val properties = Regex("(?m)^public va[lr] (?:(\\w+)\\.)?(\\w+): (\\w+)").findAll(source)
      .map { it.destructured }
    for ((receiver, group) in properties.toList().groupBy { it.component1() }) {
      val global = receiver.isEmpty()
      lines += group.joinToString(
        ", ",
        prefix = if (global) "" else "$receiver: ",
      ) { (_, name, type) ->
        if (global) "$name: $type" else ".$name: $type"
      }
    }
    // Only the control functions take a lambda; the page explains them.
    val named = functions.filter { !it.first && it.second.result.isNotEmpty() }.map { it.second }
    for ((name, group) in named.groupBy { it.name }) {
      lines += group.groupBy { it.result }.entries.joinToString("; ") { (result, overloads) ->
        overloads.joinToString(" | ") { f ->
          "${f.receiver?.let { "$it." }.orEmpty()}$name(${f.parameters.joinToString()})"
        } + if (name == "local") "" else ": $result"
      }
    }
    return lines.joinToString("\n", postfix = "\n")
  }

  private val symbols =
    mapOf(
      "plus" to "+",
      "minus" to "-",
      "times" to "*",
      "div" to "/",
      "unaryMinus" to "-",
      "get" to "[]",
    )
}
