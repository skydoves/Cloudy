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
    val text = page.readText().replace("\r\n", "\n")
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

  /** The overloads of one name, as lists of parameter types with the receiver first. */
  private class Operation(val name: String, val overloads: List<Pair<List<String>, String>>) {
    val shape = overloads.toSet()
  }

  private fun operations(): String {
    val comment = Regex("(?s)/\\*.*?\\*/|//[^\n]*")
    val source = listOf("ShaderValues.kt", "ShaderMath.kt", "TraceContext.kt").joinToString("\n") {
      root.resolve("cloudy/src/commonMain/kotlin/com/skydoves/cloudy/edsl/$it").readText()
    }.replace(comment, "")

    val receiver = "(?:(\\w+)\\.)?"
    val signature =
      "(?m)^public (?:operator |infix )?fun $receiver(\\w+)\\(([^)]*)\\)(?:: (\\w+))?"
    // Only the control functions take a lambda and return nothing; the page explains them.
    val operations = Regex(signature).findAll(source).map { it.destructured }
      .filter { (_, _, _, result) -> result.isNotEmpty() && result != "ShaderLocal" }
      .groupBy({ (_, name) -> name }) { (receiver, _, parameters, result) ->
        val types = parameters.split(",").filter { it.isNotBlank() }
          .map { it.substringAfter(":").substringBefore("=").trim() }
        listOfNotNull(receiver.ifEmpty { null }) + types to result
      }
      .map { (name, overloads) -> Operation(symbols[name] ?: name, overloads.distinct()) }

    val lines = operations.groupBy { it.shape }.values.map { same ->
      same.joinToString { it.name } + ": " + describe(same.first().overloads)
    }
    val properties = Regex("(?m)^public va[lr] (?:(\\w+)\\.)?(\\w+): (\\w+)").findAll(source)
      .map { it.destructured }.toList()
    val swizzles = properties.filter { it.component1().isNotEmpty() }.groupBy { it.component1() }
      .map { (type, group) -> "$type: " + group.joinToString(" ") { ".${it.component2()}" } }
    val globals = properties.filter { it.component1().isEmpty() }
      .joinToString { (_, name, type) -> "$name: $type" }
    return (lines + swizzles + globals).joinToString("\n", postfix = "\n")
  }

  /** Lists the overloads, with `T` for the type of the result where several types work alike. */
  private fun describe(overloads: List<Pair<List<String>, String>>): String {
    val shown = if (overloads.size <= MANY) overloads else first(overloads)
    val alike = shown.groupBy { (types, result) ->
      types.joinToString(prefix = "(", postfix = ")") { if (it == result) "T" else it }
    }
    val described = alike.entries.joinToString(" | ") { (pattern, group) ->
      if (group.size > 1 && "T" in pattern) {
        "$pattern -> T for ${group.joinToString { it.second }}"
      } else {
        group.joinToString(" | ") { (types, result) -> "(${types.joinToString()}) -> $result" }
      }
    }
    return if (shown.size == overloads.size) described else "$described, and mixes with numbers"
  }

  /**
   * One overload for each result and number of arguments, and those that take a Compose color or convert a
   * vector.
   */
  private fun first(overloads: List<Pair<List<String>, String>>) =
    overloads.distinctBy { (types, result) ->
      val converted = types.singleOrNull()?.takeIf { it != result && it.last() in '2'..'4' }
      listOf(result, types.size, "Color" in types, converted)
    }

  private val symbols = mapOf(
    "plus" to "+",
    "minus" to "-",
    "times" to "*",
    "div" to "/",
    "unaryMinus" to "unary -",
    "not" to "!",
    "get" to "[]",
  )

  private companion object {
    const val MANY = 12
  }
}
