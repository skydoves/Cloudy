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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.edsl

import com.skydoves.cloudy.ExperimentalMirage

/**
 * Declares a `_tN` local for each value that a function uses more than once.
 *
 * A body builds a graph: `val q = rotate(p)` used twice is one node with two users. Printed as a tree,
 * every step of `p = rotate(p)` would multiply the source. Here each value is printed once, so the source
 * grows with the number of operations in the body.
 *
 * - Two equal expressions are one value, unless a local that they read was written in between.
 * - A sample is one value for each `eval` call. Two calls stay two samples.
 * - The local goes right before the first use, in the innermost block that has all uses. What only an [If]
 *   or a [guard] needs is computed there.
 * - A sample that does not change in a loop goes before the loop, also when it is used once, and also out of
 *   an [If] or a [guard] in the loop.
 * - An expression that is nested too deeply for the parser of Skia is split.
 * - A function call inside a later argument of a function call gets a local. The CPU renderer of Skia keeps the
 *   earlier arguments where the inner call may write its own.
 * - `p = float2(1f, p.x)` gets a local for the new value. The CPU renderer of Skia writes the components one
 *   after another, and `p.x` would already be the new one. The same goes for `p = swap(p)`.
 */
internal fun shareValues(
  statements: List<Statement>,
  result: Expression,
): Pair<List<Statement>, Expression> = ValueGraph().run {
  val root = Block(parent = null, index = 0, isLoop = false)
  read(statements, root)
  use(result, root, root.entries.size).let { root.exit = it }
  place()
  write(root) to print(root.exit!!)
}

/**
 * How deep an expression may nest. Skia refuses more than about 47 levels: an operation takes up to 2 of
 * them, and a block around the expression takes 3.
 */
private const val MAX_DEPTH = 20
private const val BLOCK_DEPTH = 2
private const val MIN_DEPTH = 4

/** One value of the function. [node] has [HOLE] in place of each of the [children]. */
private class Value(
  val id: Int,
  val node: Expression,
  val children: List<Value>,
  /** The depth of the innermost block that a local read here got its value in. */
  val bornDepth: Int,
) {
  var uses = 0
  var isDeclared = false
  var name: String? = null

  /** The locals that get the value. */
  val writtenTo = mutableSetOf<String>()

  /** Whether the value is a vector with parts from different places, or may be one in a declared function. */
  private val isVectorOfParts: Boolean
    get() = node is Call && node.type.components > 1 &&
      (isFunctionCall || (children.size > 1 && node.functionName == node.type.name.lowercase()))

  /** Whether printing the value prints such a vector made from [local]. */
  fun rearranges(local: String, inVector: Boolean = false): Boolean = if (node is VarRef) {
    inVector && node.name == local
  } else {
    children.any { !it.isDeclared && it.rearranges(local, inVector || isVectorOfParts) }
  }

  /** Where the value is needed first: before [index] in [block]. */
  var block: Block? = null
  var index = 0

  val isLeaf: Boolean get() = children.isEmpty()
  val isSample: Boolean get() = node is SampleContent || node is SampleTexture

  /** Whether the value is a call of a function that the source declares, not of a built-in one. */
  val isFunctionCall: Boolean
    get() = node is Call && node.functionName !in MirageReservedNames.BUILTIN_FUNCTIONS

  /** Whether printing the value prints such a call. */
  var printsFunctionCall = false

  fun neededAt(block: Block, index: Int) {
    var mine: Block = this.block ?: block.also { this.index = index }
    var other = block
    var otherIndex = index
    while (mine !== other) {
      if (mine.depth >= other.depth) {
        this.index = mine.index
        mine = mine.parent!!
      } else {
        otherIndex = other.index
        other = other.parent!!
      }
    }
    this.block = mine
    this.index = minOf(this.index, otherIndex)
  }
}

/** The statements between two braces. [index] is the place in [parent] of the statement it belongs to. */
private class Block(val parent: Block?, val index: Int, val isLoop: Boolean) {
  val depth: Int = if (parent == null) 0 else parent.depth + 1
  val entries = mutableListOf<Entry>()

  /** The value that the block returns, for a function and a [guard]. */
  var exit: Value? = null

  /** The values to declare before each statement, or before [exit]. */
  val declarations = mutableMapOf<Int, MutableList<Value>>()
}

private class Entry(val statement: Statement, val value: Value?, val blocks: List<Block>)

/** What a local holds between two writes. A value that reads another version is another value. */
private class Version(val bornDepth: Int)

private data class Key(val node: Expression, val children: List<Int>, val identity: Any?)

private val HOLE = Literal(0f)

private class ValueGraph {
  private val values = mutableListOf<Value>()
  private val known = HashMap<Key, Value>()
  private val localReaders = LocalReaders()

  /** The values of the nodes that no write can change. */
  private val unchanging = HashMap<Identity, Value>()
  private var versions = mapOf<String, Version>()
  private var names = 0
  private var deepestBlock = 0

  fun read(statements: List<Statement>, block: Block) {
    deepestBlock = maxOf(deepestBlock, block.depth)
    for (statement in statements) {
      val index = block.entries.size
      fun nested(isLoop: Boolean = false) = Block(block, index, isLoop)

      block.entries += when (statement) {
        is Assign -> {
          val value = use(statement.value, block, index)
          versions = versions + (statement.name to Version(block.depth))
          Entry(statement, value, emptyList())
        }

        is Reassign -> {
          val value = use(statement.value, block, index)
          value.writtenTo += statement.name
          versions = versions + (statement.name to Version(block.depth))
          Entry(statement, value, emptyList())
        }

        is DeclareLocal -> {
          versions = versions + (statement.name to Version(block.depth))
          Entry(statement, null, emptyList())
        }

        is EarlyReturn -> {
          val condition = use(statement.condition, block, index)
          val before = versions
          val body = nested()
          read(statement.body, body)
          body.exit = use(statement.value, body, body.entries.size)
          versions = before
          Entry(statement, condition, listOf(body))
        }

        is IfBlock -> {
          val condition = use(statement.condition, block, index)
          val before = versions
          val body = nested().also { read(statement.body, it) }
          versions = before
          val elseBody = nested().also { read(statement.elseBody, it) }
          versions = before.renewed(written(statement.body + statement.elseBody), block.depth)
          Entry(statement, condition, listOf(body, elseBody))
        }

        is LoopStatement -> {
          // The loop compares its index to the count each time, so it reads a local and not the expression.
          val count = use(statement.count, block, index).also { it.isDeclared = !it.isLeaf }
          val body = nested(isLoop = true)
          val before = versions
          val changed = written(statement.body)
          versions = before.renewed(changed, body.depth) +
            (statement.indexName to Version(body.depth))
          read(statement.body, body)
          versions = before.renewed(changed, block.depth)
          Entry(statement, count, listOf(body))
        }

        is ReadMark -> unresolved()
      }
    }
  }

  private fun Map<String, Version>.renewed(names: Set<String>, depth: Int): Map<String, Version> =
    this + names.filter { it in this }.associateWith { Version(depth) }

  private fun written(statements: List<Statement>): Set<String> = buildSet {
    fun visit(statements: List<Statement>) {
      for (statement in statements) {
        when (statement) {
          is Reassign -> add(statement.name)

          is IfBlock -> {
            visit(statement.body)
            visit(statement.elseBody)
          }

          is LoopStatement -> visit(statement.body)

          // The function ends after the body of an EarlyReturn, so nothing sees its writes.
          is EarlyReturn, is Assign, is DeclareLocal, is ReadMark -> Unit
        }
      }
    }
    visit(statements)
  }

  /** The value of [node] for a statement at [index] in [block]. */
  fun use(node: Expression, block: Block, index: Int): Value {
    val value = valueOf(node, HashMap())
    value.uses++
    value.neededAt(block, index)
    return value
  }

  /** [seen] keeps a node that is reached on many paths from being visited on each of them. */
  private fun valueOf(node: Expression, seen: HashMap<Identity, Value>): Value =
    (if (node in localReaders) seen else unchanging).getOrPut(Identity(node)) {
      val children = children(node).map { valueOf(it, seen) }
      val version = (node as? VarRef)?.let { versions.getValue(it.name) }
      val key = Key(
        withChildren(node) { HOLE },
        children.map { it.id },
        if (node is SampleContent || node is SampleTexture) Identity(node) else version,
      )
      known.getOrPut(key) {
        for (child in children) child.uses++
        val bornDepth = maxOf(version?.bornDepth ?: 0, children.maxOfOrNull { it.bornDepth } ?: 0)
        Value(values.size, key.node, children, bornDepth).also { values += it }
      }
    }

  /** Decides which values get a local, and where. */
  fun place() {
    val depths = IntArray(values.size)
    val maxDepth = maxOf(MIN_DEPTH, MAX_DEPTH - BLOCK_DEPTH * deepestBlock)
    for (value in values) {
      if (value.isLeaf) continue
      if (value.isFunctionCall) {
        value.children.drop(1).filter { it.printsFunctionCall }.forEach { it.isDeclared = true }
      }
      value.printsFunctionCall = value.isFunctionCall ||
        value.children.any { it.printsFunctionCall && !it.isDeclared }
      depths[value.id] = 1 + value.children.maxOf { if (it.isDeclared) 0 else depths[it.id] }
      if (value.uses > 1 || depths[value.id] >= maxDepth ||
        value.writtenTo.any(value::rearranges)
      ) {
        value.isDeclared = true
      }
    }

    // A value comes after its children in the list, so backwards every user is placed before the used.
    for (value in values.asReversed()) {
      if (value.isLeaf) continue
      if (value.isSample) leaveLoops(value)
      val block = value.block!!
      if (value.isDeclared) {
        block.declarations.getOrPut(value.index) { mutableListOf() } += value
      }
      for (child in value.children) child.neededAt(block, value.index)
    }
  }

  private fun leaveLoops(sample: Value) {
    val loop = generateSequence(sample.block) { it.parent }
      .filter { it.isLoop && it.depth > sample.bornDepth }
      .lastOrNull() ?: return
    sample.block = loop.parent
    sample.index = loop.index
    sample.isDeclared = true
  }

  fun write(block: Block): List<Statement> = buildList {
    block.entries.forEachIndexed { index, entry ->
      declare(block, index)
      val value = entry.value?.let(::print)
      add(
        when (val statement = entry.statement) {
          is Assign -> Assign(statement.name, value!!)

          is Reassign -> Reassign(statement.name, value!!)

          is EarlyReturn -> {
            val body = entry.blocks.single()
            EarlyReturn(value!!, write(body), print(body.exit!!))
          }

          is IfBlock -> IfBlock(value!!, write(entry.blocks[0]), write(entry.blocks[1]))

          is LoopStatement ->
            statement.copy(count = value!!, body = write(entry.blocks.single()))

          is DeclareLocal, is ReadMark -> statement
        },
      )
    }
    declare(block, block.entries.size)
  }

  private fun MutableList<Statement>.declare(block: Block, index: Int) {
    for (value in block.declarations[index].orEmpty().sortedBy { it.id }) {
      val expression = printInline(value)
      val name = "_t${names++}"
      value.name = name
      add(Assign(name, expression))
    }
  }

  fun print(value: Value): Expression =
    if (value.isDeclared) VarRef(value.name!!, value.node.type) else printInline(value)

  private fun printInline(value: Value): Expression {
    val children = value.children.iterator()
    return withChildren(value.node) { print(children.next()) }
  }
}
