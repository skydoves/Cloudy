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
package com.skydoves.cloudy.internal

import com.skydoves.cloudy.internal.AgslToken.Kind

/** A translated shader: [body] is the source's own code, and [helpers] are the functions it now needs. */
internal class GlslEsTranslation(val helpers: String, val body: String) {

  /**
   * The whole fragment shader. A compile error counts lines from the one after the first
   * [linesBeforeKernel] of the source.
   */
  fun fragmentShader(linesBeforeKernel: Int = 0): String =
    "#version 300 es\nprecision highp float;\nprecision highp int;\n" +
      MirageGlslEs.CONTENT_HELPER + "out vec4 _glesFragColor;\n" + helpers +
      withKernelAsLineOne(linesBeforeKernel) +
      // AGSL counts rows from the top, and gl_FragCoord from the bottom.
      "\nvoid main() {\n" +
      "  vec2 xy = vec2(gl_FragCoord.x, _glesResolution.y - gl_FragCoord.y);\n" +
      "  _glesFragColor = $ENTRY_POINT(xy);\n}\n"

  // The translation keeps every line break of the source.
  private fun withKernelAsLineOne(linesBefore: Int): String {
    var start = 0
    repeat(linesBefore) { start = body.indexOf('\n', start) + 1 }
    return body.substring(0, start) + "#line 1\n" + body.substring(start)
  }
}

/**
 * Translates an AGSL source to the declarations of a GLSL ES 3.00 fragment shader. Its `main` becomes
 * [ENTRY_POINT], and reads of the content become calls of `_glesSampleContent`.
 *
 * AGSL turns number literals and `half` values into the type a place asks for, and GLSL ES does not. So the
 * source is parsed and every expression gets a type, but nothing is printed from the parse: only the tokens
 * that GLSL ES spells differently are edited.
 *
 * It assumes a source that Skia accepts. Anything else may pass through and fail in the GLSL compiler.
 *
 * @throws UnsupportedAgslException for syntax it does not know.
 */
internal fun translateAgsl(source: String): GlslEsTranslation = AgslTranslator(source).translate()

/** What `main` is called in the translated source. */
internal const val ENTRY_POINT = "_glesMain"

private class Variable(val type: AgslType, val glslName: String)

private class Overload(
  val parameters: List<AgslType>,
  val result: AgslType,
  val glslName: String,
) {
  var isDefined = false
}

/** A parsed expression: the [tokens] it spans, and whether it is one number, maybe with a sign. */
private class Operand(val type: AgslType, val tokens: IntRange, val isNumber: Boolean = false)

private class AgslTranslator(private val source: String) {
  private val tokens = tokenizeAgsl(source)
  private val edits = AgslTokenEdits(source, tokens)
  private val helpers = LinkedHashSet<String>()

  private val scopes = ArrayList<HashMap<String, Variable>>()
  private val functions = HashMap<String, ArrayList<Overload>>()
  private val structs = HashMap<String, LinkedHashMap<String, AgslType>>()
  private var returnType = AgslType.Void

  private var depth = 0
  private var next = 0
  private val token: AgslToken get() = tokens[next]

  fun translate(): GlslEsTranslation {
    inScope { while (token.kind != Kind.End) topLevelDeclaration() }
    if ("main" !in functions) unsupported("a source without a main function")
    return GlslEsTranslation(helpers.joinToString(""), edits.apply())
  }

  // Tokens

  private fun unsupported(construct: String, at: AgslToken = token): Nothing =
    throw UnsupportedAgslException(construct, at.line)

  private fun at(text: String, offset: Int = 0): Boolean =
    tokens.getOrNull(next + offset)?.let { it.kind != Kind.End && it.text == text } == true

  private fun skip(text: String): Boolean = at(text).also { if (it) next++ }

  private fun expect(text: String) {
    if (!skip(text)) unsupported("'${token.text}' where '$text' is expected")
  }

  private fun name(): String {
    if (token.kind != Kind.Name) unsupported("'${token.text}' where a name is expected")
    return tokens[next++].text
  }

  private fun rename(token: Int, text: String) {
    if (tokens[token].text != text) edits.replace(token, text)
  }

  /** Runs the parser one level deeper. Skia limits the nesting too, and far below the stack size. */
  private inline fun <T> nested(parse: () -> T): T {
    if (++depth > MAX_DEPTH) unsupported("code nested deeper than $MAX_DEPTH levels")
    return parse().also { depth-- }
  }

  /** The translation adds a sampler called `content`, so nothing else may keep that name. */
  private fun glslName(name: String): String =
    if (name in CALLED_BY_OUTPUT) "_gles_$name" else MirageGlslEs.glslName(name)

  /** GLSL ES reads `.length` as the call that returns the size of an array. */
  private fun fieldName(name: String): String =
    if (name == "length") "_gles_length" else MirageGlslEs.glslName(name)

  // Scopes

  private fun inScope(block: () -> Unit) {
    scopes += HashMap()
    block()
    scopes.removeAt(scopes.lastIndex)
  }

  private fun declare(name: String, variable: Variable) {
    scopes.last()[name] = variable
  }

  private fun find(name: String): Variable? = scopes.asReversed().firstNotNullOfOrNull { it[name] }

  private fun typeNamed(name: String): AgslType? =
    if (name in structs) AgslType(AgslType.Base.Struct, struct = name) else AgslType.named(name)

  // Declarations

  private fun topLevelDeclaration() {
    if (skip(";")) return
    if (at("struct")) return structDeclaration()
    val start = next
    if (skip("layout")) {
      while (!skip(")")) {
        if (token.kind == Kind.End) unsupported("a layout without its ')'")
        next++
      }
      edits.remove(start until next)
    }
    if (token.text in PRECISIONS && at("uniform", offset = 1)) {
      edits.remove(next..next)
      next++
    }
    if (skip("uniform")) return uniformDeclaration(start)
    qualifiers()
    val type = type()
    if (at("(", offset = 1)) function(type) else declarators(type)
  }

  private fun structDeclaration() {
    next++
    val nameToken = next
    val struct = name()
    rename(nameToken, glslName(struct))
    expect("{")
    val fields = LinkedHashMap<String, AgslType>()
    while (!skip("}")) {
      qualifiers()
      val type = type()
      do {
        val fieldToken = next
        val field = name()
        rename(fieldToken, fieldName(field))
        fields[field] = arraySuffix(type)
      } while (skip(","))
      expect(";")
    }
    if (token.kind == Kind.Name) unsupported("a variable declared together with its struct")
    expect(";")
    structs[struct] = fields
  }

  private fun uniformDeclaration(start: Int) {
    qualifiers()
    val type = type()
    val name = tokens[next].text
    when {
      type == AgslType.Shader && name != CONTENT -> unsupported("the texture '$name'")

      type != AgslType.Shader && name in CALLED_BY_OUTPUT ->
        unsupported("a uniform called '$name'")

      type != AgslType.Float2 && name == STD_RESOLUTION -> unsupported("the type of '$name'")

      // Both are declared together with the function that samples the content.
      type == AgslType.Shader || name == STD_RESOLUTION -> {
        declare(name, Variable(type, if (name == CONTENT) name else "_glesResolution"))
        next++
        expect(";")
        edits.remove(start until next)
      }

      else -> declarators(type) { later ->
        if (later in CALLED_BY_OUTPUT || later == STD_RESOLUTION) {
          unsupported("a uniform called '$later' in a list")
        }
      }
    }
  }

  /** Reads qualifiers, and puts them in the one order that GLSL ES accepts. */
  private fun qualifiers() {
    val found = ArrayList<Int>()
    while (token.text in QUALIFIERS || token.text in SKIA_QUALIFIERS) {
      if (token.text in SKIA_QUALIFIERS) edits.replace(next, "") else found += next
      next++
    }
    val ordered = found.map { tokens[it].text }.sortedBy { QUALIFIERS.indexOf(it) }
    found.zip(ordered) { token, qualifier -> rename(token, qualifier) }
  }

  private fun type(): AgslType {
    val name = token
    val type = typeNamed(name()) ?: unsupported("the type '${name.text}'", name)
    rename(next - 1, if (type.struct != null) glslName(name.text) else type.glsl)
    return arraySuffix(type)
  }

  private fun arraySuffix(type: AgslType): AgslType {
    if (!skip("[")) return type
    expression()
    expect("]")
    return type.copy(isArray = true)
  }

  private fun declarators(type: AgslType, check: (name: String) -> Unit = {}) {
    do {
      check(token.text)
      val nameToken = next
      val name = name()
      val glslName = glslName(name)
      rename(nameToken, glslName)
      val declared = arraySuffix(type)
      if (skip("=")) convert(assignment(), declared)
      declare(name, Variable(declared, glslName))
    } while (skip(","))
    expect(";")
  }

  private fun function(result: AgslType) {
    val nameToken = next
    val name = name()
    expect("(")
    val parameters = ArrayList<Pair<String, Variable>>()
    if (at("void") && at(")", offset = 1)) next++
    while (!skip(")")) {
      qualifiers()
      val type = type()
      val parameterToken = next
      val parameter = if (token.kind == Kind.Name) name() else ""
      val glslName = glslName(parameter)
      if (parameter.isNotEmpty()) rename(parameterToken, glslName)
      parameters += parameter to Variable(arraySuffix(type), glslName)
      if (!at(")")) expect(",")
    }
    val overload = overload(name, parameters.map { it.second.type }, result)
    rename(nameToken, overload.glslName)
    if (skip(";")) return
    if (overload.isDefined) {
      unsupported("functions '$name' that differ only in an array size", tokens[nameToken])
    }
    overload.isDefined = true
    returnType = result
    inScope {
      for ((parameter, variable) in parameters) declare(parameter, variable)
      expect("{")
      statementsUntilBrace()
    }
  }

  /**
   * The overload of [name] that takes [parameters], new unless a prototype declared it. GLSL ES rejects a
   * function that shares its name with a built-in one, and `half` and `float` overloads become the same
   * signature there, so those get a name of their own.
   */
  private fun overload(name: String, parameters: List<AgslType>, result: AgslType): Overload {
    val overloads = functions.getOrPut(name) { ArrayList() }
    overloads.firstOrNull { it.parameters == parameters }?.let { return it }
    val glslName = when {
      name == "main" -> ENTRY_POINT
      overloads.isEmpty() && name !in GLSL_FUNCTIONS -> glslName(name)
      else -> "_gles${overloads.size}$name"
    }
    return Overload(parameters, result, glslName).also { overloads += it }
  }

  // Statements

  private fun statementsUntilBrace() {
    while (!skip("}")) statement()
  }

  private fun statement(): Unit = nested {
    when {
      skip("{") -> inScope { statementsUntilBrace() }

      skip(";") -> Unit

      skip("if") -> {
        parenthesized()
        statement()
        if (skip("else")) statement()
      }

      skip("for") -> inScope { forLoop() }

      skip("switch") -> inScope { switch() }

      skip("return") -> {
        if (!at(";")) convert(expression(), returnType)
        expect(";")
      }

      skip("break") || skip("continue") -> expect(";")

      token.text in UNSUPPORTED_STATEMENTS -> unsupported("a '${token.text}' statement")

      token.kind == Kind.End -> unsupported("a missing '}'")

      startsDeclaration() -> {
        qualifiers()
        declarators(type())
      }

      else -> {
        expression()
        expect(";")
      }
    }
  }

  private fun parenthesized() {
    expect("(")
    expression()
    expect(")")
  }

  private fun forLoop() {
    expect("(")
    if (startsDeclaration()) {
      qualifiers()
      declarators(type())
    } else {
      if (!at(";")) expression()
      expect(";")
    }
    if (!at(";")) expression()
    expect(";")
    if (!at(")")) expression()
    expect(")")
    statement()
  }

  private fun switch() {
    parenthesized()
    expect("{")
    if (skip("}")) return
    while (!at("}")) {
      if (skip("case")) {
        ternary()
      } else if (!skip("default")) {
        statement()
        continue
      }
      expect(":")
    }
    // GLSL ES wants a statement after the last label, and an empty one does not count.
    edits.insertAfter(next - 1, " break;")
    next++
  }

  /** Whether a declaration starts here: a qualifier, or a type that a name follows. */
  private fun startsDeclaration(): Boolean {
    if (token.kind != Kind.Name) return false
    if (token.text in QUALIFIERS) return true
    if (typeNamed(token.text) == null) return false
    var after = next + 1
    if (tokens[after].text == "[") {
      while (tokens[after].kind != Kind.End && tokens[after].text != "]") after++
      after++
    }
    return tokens.getOrNull(after)?.kind == Kind.Name
  }

  // Expressions

  /** Turns integer literals in [operand] into the real number that [target] needs. */
  private fun convert(operand: Operand, target: AgslType) {
    if (!target.isReal || !operand.type.isInteger || !operand.type.isScalar) return
    // `1 / 2` stays an integer division, which gives 0 in Skia too.
    if (operand.isNumber) {
      edits.insertAfter(operand.tokens.last, ".0")
    } else {
      edits.wrap(operand.tokens, "float(", ")")
    }
  }

  private fun unify(left: Operand, right: Operand) {
    convert(left, right.type)
    convert(right, left.type)
  }

  private fun expression(): Operand {
    var result = assignment()
    while (skip(",")) {
      val last = assignment()
      result = Operand(last.type, result.tokens.first..last.tokens.last)
    }
    return result
  }

  private fun assignment(): Operand = nested {
    val target = ternary()
    if (token.text !in ASSIGNMENTS) {
      target
    } else {
      next++
      val value = assignment()
      convert(value, target.type)
      Operand(target.type, target.tokens.first..value.tokens.last)
    }
  }

  private fun ternary(): Operand {
    val condition = binary(0)
    if (!skip("?")) return condition
    val ifTrue = assignment()
    expect(":")
    val ifFalse = assignment()
    unify(ifTrue, ifFalse)
    val type = ifTrue.type.copy(
      base = AgslType.commonBase(listOf(ifTrue.type, ifFalse.type)),
      isLiteral = ifTrue.type.isLiteral && ifFalse.type.isLiteral,
    )
    return Operand(type, condition.tokens.first..ifFalse.tokens.last)
  }

  private fun binary(level: Int): Operand {
    if (level == BINARY_OPERATORS.size) return unary()
    var left = binary(level + 1)
    while (token.kind == Kind.Symbol && token.text in BINARY_OPERATORS[level]) {
      val operator = tokens[next++].text
      val right = binary(level + 1)
      unify(left, right)
      val type = if (operator in ARITHMETIC) {
        AgslType.arithmetic(operator, left.type, right.type)
      } else {
        AgslType.Bool
      }
      left = Operand(type, left.tokens.first..right.tokens.last)
    }
    return left
  }

  private fun unary(): Operand {
    if (token.kind != Kind.Symbol || token.text !in PREFIX_OPERATORS) return postfix()
    val first = next
    val isSign = tokens[next++].text.length == 1
    val operand = nested { unary() }
    return Operand(operand.type, first..operand.tokens.last, isNumber = operand.isNumber && isSign)
  }

  private fun postfix(): Operand {
    var value = primary()
    while (true) {
      value = when {
        skip("[") -> {
          expression()
          expect("]")
          Operand(value.type.element().copy(isLiteral = false), value.tokens.first until next)
        }

        skip("++") || skip("--") -> Operand(value.type, value.tokens.first until next)

        skip(".") -> member(value)

        else -> return value
      }
    }
  }

  private fun primary(): Operand {
    val first = next
    val start = tokens[next++]
    return when (start.kind) {
      Kind.Integer -> {
        // A leading 0 makes an octal or a hexadecimal number, which has no real spelling.
        val isDecimal = start.text == "0" || start.text[0] != '0'
        // GLSL ES wraps a larger number around to a negative one.
        if (!fitsInt(start.text)) unsupported("the number ${start.text}", start)
        Operand(AgslType.IntegerLiteral, first..first, isNumber = isDecimal)
      }

      Kind.Real -> Operand(AgslType.RealLiteral, first..first)

      Kind.Name -> when {
        start.text == "true" || start.text == "false" -> Operand(AgslType.Bool, first..first)

        at("(") -> call(first)

        else -> {
          val variable = find(start.text) ?: unsupported("the name '${start.text}'", start)
          rename(first, variable.glslName)
          Operand(variable.type, first..first)
        }
      }

      else -> {
        if (start.text != "(") unsupported("'${start.text}' in an expression", start)
        val inner = expression()
        expect(")")
        Operand(inner.type, first until next)
      }
    }
  }

  private fun fitsInt(number: String): Boolean = when {
    number.startsWith("0x", ignoreCase = true) -> number.drop(2).toIntOrNull(16)
    number.startsWith("0") -> number.toIntOrNull(8)
    else -> number.toIntOrNull()
  } != null

  // Calls

  private fun call(nameToken: Int): Operand {
    val name = tokens[nameToken].text
    expect("(")
    val arguments = ArrayList<Operand>()
    if (!at(")")) {
      do arguments += assignment() while (skip(","))
    }
    expect(")")
    val constructed = typeNamed(name)
    val result = when {
      constructed?.struct != null -> {
        rename(nameToken, glslName(name))
        structs.getValue(name).values.zip(arguments) { field, argument -> convert(argument, field) }
        constructed
      }

      constructed != null -> {
        rename(nameToken, constructed.glsl)
        constructed
      }

      else -> functionCall(nameToken, arguments)
    }
    return Operand(result, nameToken until next)
  }

  private fun functionCall(nameToken: Int, arguments: List<Operand>): AgslType {
    val name = tokens[nameToken].text
    val overload = functions[name].orEmpty()
      .mapNotNull { overload -> overload.cost(arguments)?.let { overload to it } }
      .minByOrNull { it.second }?.first
    if (overload == null) return builtInCall(nameToken, arguments)
    val isExact = arguments.zip(overload.parameters) { argument, parameter ->
      argument.type.base == parameter.base && !argument.type.isLiteral
    }.all { it }
    // Skia weighs its own overloads as well, and those are not listed here.
    if (!isExact && arguments.size in BUILT_IN_ARGUMENTS[name].orEmpty()) {
      unsupported("a call of '$name', which may mean the built-in function", tokens[nameToken])
    }
    rename(nameToken, overload.glslName)
    overload.parameters.zip(arguments) { parameter, argument -> convert(argument, parameter) }
    return overload.result
  }

  private fun Overload.cost(arguments: List<Operand>): Int? {
    if (arguments.size != parameters.size) return null
    return parameters.zip(arguments) { parameter, it ->
      it.type.costTo(parameter) ?: return null
    }.sum()
  }

  private fun builtInCall(nameToken: Int, arguments: List<Operand>): AgslType {
    val name = tokens[nameToken].text
    if (arguments.isEmpty()) unsupported("the call of '$name'", tokens[nameToken])
    val types = arguments.map { it.type }
    val widest = AgslType.widest(types)
    when (name) {
      "any", "all" -> return AgslType.Bool
      in COMPONENT_COMPARISONS -> return widest.copy(base = AgslType.Base.Bool)
    }
    // No built-in function of AGSL takes an integer.
    for (argument in arguments) convert(argument, AgslType.Float)
    if (name == "saturate") {
      // Not a helper function, because the call may initialize a constant.
      edits.replace(nameToken, "clamp")
      edits.insertAfter(arguments.last().tokens.last, ", 0.0, 1.0")
    } else {
      HELPERS[name]?.let { helper ->
        helpers += helper
        edits.replace(nameToken, "_gles_$name")
      }
    }
    val isHalf = name in HALF_RESULTS || AgslType.commonBase(types) == AgslType.Base.Half
    val base = if (isHalf) AgslType.Base.Half else AgslType.Base.Float
    val shape = when (name) {
      in SCALAR_RESULTS -> AgslType.Float
      else -> widest
    }
    return shape.copy(base = base, isLiteral = false)
  }

  // Members

  private fun member(value: Operand): Operand {
    val dot = next - 1
    val memberToken = next
    val member = name()
    if (value.type == AgslType.Shader) {
      if (member != "eval") unsupported("'.$member' on a shader", tokens[memberToken])
      edits.remove(value.tokens)
      edits.replace(value.tokens.first, "_glesSampleContent")
      edits.remove(dot..memberToken)
      parenthesized()
      return Operand(AgslType.Half4, value.tokens.first until next)
    }
    val span = value.tokens.first..memberToken
    val struct = value.type.struct ?: return Operand(swizzle(value, dot, member), span)
    val type = structs.getValue(struct)[member] ?: unsupported("the field '$member'")
    rename(memberToken, fieldName(member))
    return Operand(type, span)
  }

  /** Reads the components [swizzle], which in AGSL may repeat a scalar or contain the constants 0 and 1. */
  private fun swizzle(value: Operand, dot: Int, swizzle: String): AgslType {
    val field = dot + 1
    val components = swizzle.map { component ->
      SWIZZLE_SETS.firstNotNullOfOrNull { set -> set.indexOf(component).takeIf { it >= 0 } }
        ?: if (component == '0' || component == '1') component else unsupported("'.$swizzle'")
    }
    // Skia types a real literal as `float` once it is swizzled.
    val base = if (value.type == AgslType.RealLiteral) AgslType.Base.Float else value.type.base
    val result = AgslType(base, rows = components.size)
    val read = components.filterIsInstance<Int>().distinct()
    val constants = components.filterIsInstance<Char>().distinct()
    if (read.isEmpty() || components.size > 4) unsupported("'.$swizzle'", tokens[field])
    val isScalar = value.type.isScalar
    when {
      constants.isEmpty() && isScalar -> {
        edits.remove(dot..field)
        if (components.size > 1) edits.wrap(value.tokens, "${result.glsl}(", ")")
      }

      constants.isEmpty() ->
        if (swizzle.any { it.isUpperCase() }) edits.replace(field, read(components, ALL))

      else -> {
        // `v.g0r1` becomes `vec4(v.gr, 0.0, 1.0).xzyw`, which evaluates `v` once.
        val parts = read + constants
        val order = read(components, parts)
        val packed = result.copy(rows = parts.size).glsl
        edits.wrap(value.tokens, "$packed(", "")
        edits.replace(dot, if (isScalar) "" else ".")
        edits.replace(
          field,
          (if (isScalar) "" else read(read, ALL)) +
            constants.joinToString("") { ", ${constant(it, result)}" } +
            ")" + if (components == parts) "" else ".$order",
        )
      }
    }
    return result
  }

  /** The swizzle that picks [components] out of a vector that holds [from]. */
  private fun read(components: List<Any>, from: List<Any>): String =
    components.joinToString("") { XYZW[from.indexOf(it)].toString() }

  private fun constant(component: Char, type: AgslType): String = when {
    type.isReal -> "$component.0"
    type.isInteger -> "$component"
    else -> if (component == '1') "true" else "false"
  }

  private companion object {
    const val MAX_DEPTH = 100
    const val CONTENT = "content"

    /** Names the translation reads or calls anywhere, so that no variable may hide them. */
    val CALLED_BY_OUTPUT = setOf(CONTENT, "clamp")
    const val XYZW = "xyzw"
    val ALL = listOf(0, 1, 2, 3)
    val SWIZZLE_SETS = listOf(XYZW, "rgba", "stpq", "LTRB")

    /** In the order that GLSL ES wants. */
    val QUALIFIERS = listOf("const", "in", "out", "inout", "highp", "mediump", "lowp")
    val PRECISIONS = setOf("highp", "mediump", "lowp")
    val SKIA_QUALIFIERS = setOf("inline", "noinline")
    val UNSUPPORTED_STATEMENTS = setOf("while", "do", "discard")

    val ASSIGNMENTS = setOf("=", "+=", "-=", "*=", "/=")
    val ARITHMETIC = setOf("+", "-", "*", "/")
    val PREFIX_OPERATORS = setOf("-", "+", "!", "++", "--")

    /** From the loosest to the tightest. */
    val BINARY_OPERATORS = listOf(
      setOf("||"),
      setOf("^^"),
      setOf("&&"),
      setOf("==", "!="),
      setOf("<", ">", "<=", ">="),
      setOf("+", "-"),
      setOf("*", "/"),
    )

    val COMPONENT_COMPARISONS = setOf(
      "lessThan",
      "lessThanEqual",
      "greaterThan",
      "greaterThanEqual",
      "equal",
      "notEqual",
      "not",
    )
    val SCALAR_RESULTS = setOf("length", "distance", "dot")

    /** The functions of AGSL that return a half whatever they are given. */
    val HALF_RESULTS = setOf("toLinearSrgb", "fromLinearSrgb")

    /** AGSL functions that GLSL ES lacks. The content is sRGB on this path, so the conversions are too. */
    val HELPERS = mapOf(
      "unpremul" to
        "vec4 _gles_unpremul(vec4 c) { return vec4(c.rgb / max(c.a, 0.0001), c.a); }\n",
      "toLinearSrgb" to
        "vec3 _gles_toLinearSrgb(vec3 c) { vec3 a = abs(c); return sign(c) * " +
        "mix(a / 12.92, pow((a + 0.055) / 1.055, vec3(2.4)), step(0.04045, a)); }\n",
      "fromLinearSrgb" to
        "vec3 _gles_fromLinearSrgb(vec3 c) { vec3 a = abs(c); return sign(c) * " +
        "mix(a * 12.92, 1.055 * pow(a, vec3(1.0 / 2.4)) - 0.055, step(0.0031308, a)); }\n",
    )

    /** How many arguments the built-in functions of AGSL take, for the names a source may define too. */
    val BUILT_IN_ARGUMENTS: Map<String, Set<Int>> = buildMap {
      val one =
        "radians degrees sin cos tan asin acos exp log exp2 log2 sqrt inversesqrt abs sign " +
          "floor ceil fract length normalize inverse any all not saturate unpremul toLinearSrgb " +
          "fromLinearSrgb"
      val two = "mod min max pow step distance dot cross reflect matrixCompMult lessThan " +
        "lessThanEqual greaterThan greaterThanEqual equal notEqual"
      for (name in one.split(' ')) put(name, setOf(1))
      for (name in two.split(' ')) put(name, setOf(2))
      for (name in listOf(
        "clamp",
        "mix",
        "smoothstep",
        "faceforward",
        "refract",
      )) {
        put(name, setOf(3))
      }
      put("atan", setOf(1, 2))
    }

    /**
     * The built-in functions of GLSL ES 3.00 that AGSL has or reserves. [MirageGlslEs.glslName] renames the
     * others.
     */
    val GLSL_FUNCTIONS = setOf(
      "radians", "degrees", "sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh",
      "asinh", "acosh", "atanh", "pow", "exp", "log", "exp2", "log2", "sqrt", "inversesqrt", "abs",
      "sign", "floor", "trunc", "round", "roundEven", "ceil", "fract", "mod", "modf", "min", "max",
      "clamp", "mix", "step", "smoothstep", "isnan", "isinf", "floatBitsToInt", "floatBitsToUint",
      "intBitsToFloat", "uintBitsToFloat", "length", "distance", "dot", "cross", "normalize",
      "faceforward", "reflect", "refract", "matrixCompMult", "outerProduct", "transpose",
      "determinant", "inverse", "lessThan", "lessThanEqual", "greaterThan", "greaterThanEqual",
      "equal", "notEqual", "any", "all", "not", "dFdx", "dFdy", "fwidth",
      "packUnorm2x16", "unpackUnorm2x16",
    )
  }
}
