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

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Matrix44
import android.graphics.Mesh
import android.graphics.NinePatch
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.fonts.Font
import android.graphics.text.MeasuredText
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

/**
 * Compose runs the drawing of a layer and of all layers inside it again for a canvas without hardware
 * acceleration. This passes one that adds up what is drawn instead of drawing it.
 *
 * Some objects cannot be read back, such as a dash effect, and a drawing may make a new one each time it
 * runs. They count by their identity where two runs agree on it, and by their type otherwise. Then, and
 * for a block that draws something else each time, the values of the snapshot states that the drawing
 * reads decide as well.
 */
internal actual class DrawingComparison {
  private var canvas: HashingCanvas? = null
  private var size = IntSize.Zero
  private var lastDrawing = 0L
  private var lastObjects = IntArray(0)
  private var lastStates: List<Any?> = emptyList()
  private val scope = CanvasDrawScope()
  private val states = LinkedHashSet<Any>()

  actual val isBlind: Boolean get() = canvas?.blind == true

  actual val canReplay: Boolean get() = ran && canvas?.needsHardware == false

  /** Whether the last run came to its end. */
  private var ran = false

  actual fun hasChanged(layer: GraphicsLayer): Boolean {
    if (layer.isReleased || layer.size.width <= 0 || layer.size.height <= 0) return false
    val canvas = canvas?.takeIf { size == layer.size } ?: HashingCanvas(layer.size).also {
      canvas = it
      size = layer.size
    }
    replay(layer, canvas)
    val drawing = canvas.hash
    val objects = canvas.objects()
    val values = states.stateValues()
    val drawingChanged = drawing != lastDrawing
    val previousObjects = lastObjects
    val objectsChanged = !objects.contentEquals(previousObjects)
    val previous = lastStates
    if (!drawingChanged && !objectsChanged &&
      !(canvas.imprecise && values != previous)
    ) {
      return false
    }
    lastDrawing = drawing
    lastObjects = objects

    // A second run tells a change from a block that never draws the same twice. Following the latter would
    // keep a still screen drawing.
    replay(layer, canvas)
    lastStates = states.stateValues()
    if (drawingChanged && canvas.hash == drawing) return true
    if (objectsChanged) {
      // One by one: an object made anew for each run must not hide another one that was replaced.
      val again = canvas.objects()
      for (i in 0 until minOf(objects.size, again.size, previousObjects.size)) {
        if (objects[i] == again[i] && objects[i] != previousObjects[i]) return true
      }
    }
    return values != previous && lastStates == values
  }

  private fun replay(layer: GraphicsLayer, canvas: HashingCanvas) {
    canvas.start()
    states.clear()
    ran = true
    try {
      Snapshot.observe(readObserver = { if (!canvas.ignoresStates) states += it }) {
        scope.draw(Density(1f), LayoutDirection.Ltr, ComposeCanvas(canvas), size.toSize()) {
          drawLayer(layer)
        }
      }
    } catch (_: Exception) {
      // Whatever does not run on this canvas may still run on the screen.
      canvas.giveUp()
      ran = false
    }
  }
}

internal actual val ComposeCanvas.isComparing: Boolean get() = nativeCanvas is HashingCanvas

internal actual fun ComposeCanvas.compare(value: Any?) {
  (nativeCanvas as? HashingCanvas)?.add(value)
}

internal actual fun ComposeCanvas.withoutComparing(block: () -> Unit) {
  val canvas = nativeCanvas as? HashingCanvas ?: return block()
  canvas.ignoresStates = true
  try {
    block()
  } finally {
    canvas.ignoresStates = false
  }
}

internal actual class ReplayCheck {
  private var canvas: HashingCanvas? = null
  private var size = IntSize.Zero

  actual fun canReplay(layer: GraphicsLayer, onCanvas: (ComposeCanvas) -> Unit): Boolean {
    val canvas = canvas?.takeIf { size == layer.size } ?: HashingCanvas(layer.size).also {
      canvas = it
      size = layer.size
    }
    canvas.start()
    val wrapper = ComposeCanvas(canvas)
    onCanvas(wrapper)
    return try {
      CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, wrapper, size.toSize()) {
        drawLayer(layer)
      }
      !canvas.needsHardware
    } catch (_: Exception) {
      // It may still run on the canvas of the screen.
      false
    }
  }
}

/**
 * Hashes everything drawn on it. What it cannot compare exactly sets [imprecise]. A render effect or the elevation of a layer does not reach a canvas at all.
 *
 * The bitmap is never drawn on. It gives the drawing code the clip bounds it may ask for.
 */
private class HashingCanvas(size: IntSize) :
  Canvas(Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ALPHA_8)) {

  var hash = 0L
    private set

  private var identities = IntArray(16)
  private var identityCount = 0
  var imprecise = false
    private set

  /** Whether a shader with uniforms was drawn. They change in place, and nothing reads them back. */
  var blind = false
    private set
  var ignoresStates = false

  /**
   * Whether something was drawn that comes out differently on a canvas without hardware acceleration, see
   * [ReplayCheck].
   */
  var needsHardware = false
    private set

  /** The bounds of a layer that was just saved. Compose moves the canvas next. */
  private val layerBounds = RectF()
  private var layerMayMove = false

  private val matrixValues = FloatArray(9)
  private val shaderMatrix = Matrix()
  private val pathBounds = RectF()
  private val shaders = ShaderSamples()

  fun start() {
    // Drawing code may leave a save behind.
    if (saveCount > 1) super.restoreToCount(1)
    hash = 17L
    identityCount = 0
    imprecise = false
    blind = false
    needsHardware = false
    layerMayMove = false
  }

  /** The identities of what [hash] knows by its type only, in the order it was drawn. */
  fun objects(): IntArray = identities.copyOf(identityCount)

  private fun add(value: Long) {
    hash = (hash xor value) * -0x61c8864680b583ebL
    hash = hash xor (hash ushr 32)
  }

  private fun add(value: Int) = add(value.toLong())
  private fun add(value: Float) = add(value.toRawBits())
  private fun add(value: Boolean) = add(if (value) 1 else 0)

  /** An [ImageBitmap] is often a new wrapper around the same bitmap. */
  fun add(value: Any?): Unit =
    if (value is ImageBitmap) add(value.asAndroidBitmap()) else add(value.hashCode())

  private fun add(a: Float, b: Float, c: Float, d: Float) {
    add(a)
    add(b)
    add(c)
    add(d)
  }

  private fun add(rect: RectF?) = if (rect ==
    null
  ) {
    add(0)
  } else {
    add(rect.left, rect.top, rect.right, rect.bottom)
  }

  private fun add(matrix: Matrix?) {
    if (matrix == null) return add(0)
    matrix.getValues(matrixValues)
    matrixValues.forEach(::add)
  }

  private fun add(bitmap: Bitmap) {
    add(System.identityHashCode(bitmap))
    add(bitmap.generationId)
  }

  private fun add(path: Path) {
    // A path is often reused with other contents.
    add(path.fillType)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      path.approximate(PATH_ERROR).forEach(::add)
    } else {
      path.computeBounds(pathBounds, true)
      add(pathBounds)
      imprecise = true
    }
  }

  private fun add(paint: Paint?) {
    if (paint == null) return add(0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      add(paint.colorLong)
      add(paint.blendMode)
      add(paint.shadowLayerRadius, paint.shadowLayerDx, paint.shadowLayerDy, 0f)
      add(paint.shadowLayerColorLong)
    } else {
      add(paint.color)
      addType(paint.xfermode)
    }
    add(paint.flags)
    add(paint.style)
    add(paint.strokeWidth)
    add(paint.strokeMiter)
    add(paint.strokeCap)
    add(paint.strokeJoin)
    when (val filter = paint.colorFilter) {
      null, is PorterDuffColorFilter -> add(filter)
      else -> if (isBlendModeFilter(filter)) add(filter) else addType(filter)
    }
    addType(paint.maskFilter)
    addType(paint.pathEffect)
    paint.shader?.let(::add)
  }

  private fun isBlendModeFilter(filter: ColorFilter) =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && filter is BlendModeColorFilter

  /** For objects that equal nothing but themselves, and are often made anew for each drawing. */
  private fun addType(value: Any?) {
    if (value == null) return add(0)
    add(value.javaClass.name)
    addObject(value)
  }

  private fun addObject(value: Any) {
    if (identityCount == identities.size) identities = identities.copyOf(identityCount * 2)
    identities[identityCount++] = System.identityHashCode(value)
    imprecise = true
  }

  private fun add(shader: Shader) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shader is RuntimeShader) {
      blind = true
      addObject(shader)
      return
    }
    add(if (shader.getLocalMatrix(shaderMatrix)) shaderMatrix else null)
    // The samples can miss a small detail.
    addObject(shader)
    add(shaders.hashOf(shader, width, height))
  }

  private fun addText(paint: Paint) {
    add(paint)
    add(paint.textSize)
    add(paint.textScaleX)
    add(paint.textSkewX)
    add(paint.letterSpacing)
    add(paint.typeface)
    add(paint.textAlign)
    add(paint.fontFeatureSettings)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) add(paint.fontVariationSettings)
  }

  private fun add(text: CharSequence, start: Int, end: Int) {
    for (i in start until end) add(text[i].code)
  }

  private fun add(text: CharArray, index: Int, count: Int) {
    for (i in index until index + count) add(text[i].code)
  }

  private fun add(values: FloatArray, offset: Int, count: Int) {
    for (i in offset until offset + count) add(values[i])
  }

  private fun add(values: IntArray, offset: Int, count: Int) {
    for (i in offset until offset + count) add(values[i])
  }

  // Transforms and clips. They keep working on the canvas as well, for whoever asks for the clip bounds.

  override fun save(): Int {
    add(1)
    return super.save()
  }

  override fun restore() {
    add(2)
    super.restore()
  }

  override fun restoreToCount(saveCount: Int) {
    add(3)
    add(saveCount)
    super.restoreToCount(saveCount)
  }

  // Without the layer, which would be allocated.
  private fun saveLayer(paint: Paint?, alpha: Int, l: Float, t: Float, r: Float, b: Float): Int {
    add(4)
    add(l, t, r, b)
    add(alpha)
    add(paint)
    layerBounds.set(0f, 0f, r - l, b - t)
    layerMayMove = !layerBounds.isEmpty
    return super.save()
  }

  /**
   * A translucent layer that Compose draws on such a canvas gets a buffer with the bounds it has before
   * [matrix] moves it. What it draws outside of them is cut off.
   */
  private fun checkBuffer(matrix: Matrix?) {
    if (!layerMayMove) return
    layerMayMove = false
    val moved = RectF(layerBounds)
    matrix?.mapRect(moved)
    moved.inset(ROUNDING, ROUNDING)
    if (!layerBounds.contains(moved)) needsHardware = true
  }

  override fun saveLayer(bounds: RectF?, paint: Paint?): Int {
    add(bounds)
    return saveLayer(paint, 255, 0f, 0f, 0f, 0f)
  }

  override fun saveLayer(l: Float, t: Float, r: Float, b: Float, paint: Paint?): Int =
    saveLayer(paint, 255, l, t, r, b)

  override fun saveLayerAlpha(bounds: RectF?, alpha: Int): Int {
    add(bounds)
    return saveLayer(null, alpha, 0f, 0f, 0f, 0f)
  }

  override fun saveLayerAlpha(l: Float, t: Float, r: Float, b: Float, alpha: Int): Int =
    saveLayer(null, alpha, l, t, r, b)

  @Deprecated("Deprecated in Java")
  override fun saveLayer(bounds: RectF?, paint: Paint?, saveFlags: Int): Int =
    saveLayer(bounds, paint)

  @Deprecated("Deprecated in Java")
  override fun saveLayer(
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    paint: Paint?,
    saveFlags: Int,
  ): Int = saveLayer(paint, 255, l, t, r, b)

  @Deprecated("Deprecated in Java")
  override fun saveLayerAlpha(bounds: RectF?, alpha: Int, saveFlags: Int): Int =
    saveLayerAlpha(bounds, alpha)

  @Deprecated("Deprecated in Java")
  override fun saveLayerAlpha(
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    alpha: Int,
    saveFlags: Int,
  ): Int = saveLayer(null, alpha, l, t, r, b)

  override fun translate(dx: Float, dy: Float) {
    add(5)
    add(dx)
    add(dy)
    super.translate(dx, dy)
  }

  override fun scale(sx: Float, sy: Float) {
    add(6)
    add(sx)
    add(sy)
    super.scale(sx, sy)
  }

  override fun rotate(degrees: Float) {
    add(7)
    add(degrees)
    super.rotate(degrees)
  }

  override fun skew(sx: Float, sy: Float) {
    add(8)
    add(sx)
    add(sy)
    super.skew(sx, sy)
  }

  override fun concat(matrix: Matrix?) {
    checkBuffer(matrix)
    add(9)
    add(matrix)
    super.concat(matrix)
  }

  override fun setMatrix(matrix: Matrix?) {
    add(10)
    add(matrix)
    super.setMatrix(matrix)
  }

  // The bounds that are left tell most clips apart. Paths can differ within the same bounds.
  private fun clipped(kind: Int, any: Boolean): Boolean {
    add(kind)
    return any
  }

  override fun clipRect(rect: RectF): Boolean {
    add(rect)
    return clipped(11, super.clipRect(rect))
  }

  override fun clipRect(rect: Rect): Boolean {
    add(rect)
    return clipped(11, super.clipRect(rect))
  }

  override fun clipRect(l: Float, t: Float, r: Float, b: Float): Boolean {
    add(l, t, r, b)
    return clipped(11, super.clipRect(l, t, r, b))
  }

  override fun clipRect(l: Int, t: Int, r: Int, b: Int): Boolean {
    add(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
    return clipped(11, super.clipRect(l, t, r, b))
  }

  @Deprecated("Deprecated in Java")
  @Suppress("DEPRECATION")
  override fun clipRect(rect: RectF, op: Region.Op): Boolean {
    add(rect)
    add(op)
    return clipped(12, super.clipRect(rect, op))
  }

  @Deprecated("Deprecated in Java")
  @Suppress("DEPRECATION")
  override fun clipRect(rect: Rect, op: Region.Op): Boolean {
    add(rect)
    add(op)
    return clipped(12, super.clipRect(rect, op))
  }

  @Deprecated("Deprecated in Java")
  @Suppress("DEPRECATION")
  override fun clipRect(l: Float, t: Float, r: Float, b: Float, op: Region.Op): Boolean {
    add(l, t, r, b)
    add(op)
    return clipped(12, super.clipRect(l, t, r, b, op))
  }

  override fun clipPath(path: Path): Boolean {
    add(path)
    return clipped(13, super.clipPath(path))
  }

  @Deprecated("Deprecated in Java")
  @Suppress("DEPRECATION")
  override fun clipPath(path: Path, op: Region.Op): Boolean {
    add(path)
    add(op)
    return clipped(14, super.clipPath(path, op))
  }

  @RequiresApi(Build.VERSION_CODES.O)
  override fun clipOutRect(rect: RectF): Boolean {
    add(rect)
    return clipped(15, super.clipOutRect(rect))
  }

  @RequiresApi(Build.VERSION_CODES.O)
  override fun clipOutRect(rect: Rect): Boolean {
    add(rect)
    return clipped(15, super.clipOutRect(rect))
  }

  @RequiresApi(Build.VERSION_CODES.O)
  override fun clipOutRect(l: Float, t: Float, r: Float, b: Float): Boolean {
    add(l, t, r, b)
    return clipped(15, super.clipOutRect(l, t, r, b))
  }

  @RequiresApi(Build.VERSION_CODES.O)
  override fun clipOutRect(l: Int, t: Int, r: Int, b: Int): Boolean {
    add(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
    return clipped(15, super.clipOutRect(l, t, r, b))
  }

  @RequiresApi(Build.VERSION_CODES.O)
  override fun clipOutPath(path: Path): Boolean {
    add(path)
    return clipped(16, super.clipOutPath(path))
  }

  override fun enableZ() = add(17)

  override fun disableZ() = add(18)

  // Drawing.

  private inline fun draw(kind: Int, paint: Paint?, shape: () -> Unit) {
    add(kind)
    shape()
    add(paint)
  }

  override fun drawColor(color: Int) = draw(20, null) { add(color) }

  override fun drawColor(color: Long) = draw(20, null) { add(color) }

  override fun drawColor(color: Int, mode: PorterDuff.Mode) = draw(20, null) {
    add(color)
    add(mode)
  }

  override fun drawColor(color: Int, mode: BlendMode) = draw(20, null) {
    add(color)
    add(mode)
  }

  override fun drawColor(color: Long, mode: BlendMode) = draw(20, null) {
    add(color)
    add(mode)
  }

  override fun drawARGB(a: Int, r: Int, g: Int, b: Int) =
    draw(21, null) { add(a.toFloat(), r.toFloat(), g.toFloat(), b.toFloat()) }

  override fun drawRGB(r: Int, g: Int, b: Int) = drawARGB(255, r, g, b)

  override fun drawPaint(paint: Paint) = draw(22, paint) {}

  override fun drawRect(rect: RectF, paint: Paint) = draw(23, paint) { add(rect) }

  override fun drawRect(rect: Rect, paint: Paint) = draw(23, paint) { add(rect) }

  override fun drawRect(l: Float, t: Float, r: Float, b: Float, paint: Paint) =
    draw(23, paint) { add(l, t, r, b) }

  override fun drawOval(rect: RectF, paint: Paint) = draw(24, paint) { add(rect) }

  override fun drawOval(l: Float, t: Float, r: Float, b: Float, paint: Paint) =
    draw(24, paint) { add(l, t, r, b) }

  override fun drawCircle(x: Float, y: Float, radius: Float, paint: Paint) =
    draw(25, paint) { add(x, y, radius, 0f) }

  override fun drawArc(rect: RectF, start: Float, sweep: Float, center: Boolean, paint: Paint) =
    drawArc(rect.left, rect.top, rect.right, rect.bottom, start, sweep, center, paint)

  override fun drawArc(
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    start: Float,
    sweep: Float,
    center: Boolean,
    paint: Paint,
  ) = draw(26, paint) {
    add(l, t, r, b)
    add(start)
    add(sweep)
    add(center)
  }

  override fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) =
    drawRoundRect(rect.left, rect.top, rect.right, rect.bottom, rx, ry, paint)

  override fun drawRoundRect(
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    rx: Float,
    ry: Float,
    paint: Paint,
  ) = draw(27, paint) {
    add(l, t, r, b)
    add(rx)
    add(ry)
  }

  override fun drawDoubleRoundRect(
    outer: RectF,
    outerRx: Float,
    outerRy: Float,
    inner: RectF,
    innerRx: Float,
    innerRy: Float,
    paint: Paint,
  ) = draw(28, paint) {
    add(outer)
    add(inner)
    add(outerRx, outerRy, innerRx, innerRy)
  }

  override fun drawDoubleRoundRect(
    outer: RectF,
    outerRadii: FloatArray,
    inner: RectF,
    innerRadii: FloatArray,
    paint: Paint,
  ) = draw(29, paint) {
    add(outer)
    add(inner)
    outerRadii.forEach(::add)
    innerRadii.forEach(::add)
  }

  override fun drawPath(path: Path, paint: Paint) = draw(30, paint) { add(path) }

  override fun drawPoint(x: Float, y: Float, paint: Paint) = draw(31, paint) {
    add(x)
    add(y)
  }

  override fun drawPoints(points: FloatArray, paint: Paint) =
    drawPoints(points, 0, points.size, paint)

  override fun drawPoints(points: FloatArray, offset: Int, count: Int, paint: Paint) =
    draw(32, paint) { add(points, offset, count) }

  override fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint) =
    draw(33, paint) { add(x0, y0, x1, y1) }

  override fun drawLines(points: FloatArray, paint: Paint) =
    drawLines(points, 0, points.size, paint)

  override fun drawLines(points: FloatArray, offset: Int, count: Int, paint: Paint) =
    draw(34, paint) { add(points, offset, count) }

  override fun drawBitmap(bitmap: Bitmap, x: Float, y: Float, paint: Paint?) = draw(35, paint) {
    add(bitmap)
    add(x)
    add(y)
  }

  override fun drawBitmap(bitmap: Bitmap, matrix: Matrix, paint: Paint?) = draw(36, paint) {
    add(bitmap)
    add(matrix)
  }

  override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: Rect, paint: Paint?) = draw(37, paint) {
    add(bitmap)
    add(src)
    add(dst)
  }

  override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) = draw(37, paint) {
    add(bitmap)
    add(src)
    add(dst)
  }

  @Deprecated("Deprecated in Java")
  override fun drawBitmap(
    colors: IntArray,
    offset: Int,
    stride: Int,
    x: Float,
    y: Float,
    width: Int,
    height: Int,
    hasAlpha: Boolean,
    paint: Paint?,
  ) = draw(41, paint) {
    for (row in 0 until height) add(colors, offset + row * stride, width)
    add(x, y, width.toFloat(), height.toFloat())
    add(hasAlpha)
  }

  @Deprecated("Deprecated in Java")
  override fun drawBitmap(
    colors: IntArray,
    offset: Int,
    stride: Int,
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    hasAlpha: Boolean,
    paint: Paint?,
  ) = drawBitmap(colors, offset, stride, x.toFloat(), y.toFloat(), width, height, hasAlpha, paint)

  override fun drawPatch(patch: NinePatch, dst: Rect, paint: Paint?) = draw(38, paint) {
    add(patch)
    add(dst)
  }

  override fun drawPatch(patch: NinePatch, dst: RectF, paint: Paint?) = draw(38, paint) {
    add(patch)
    add(dst)
  }

  private inline fun drawText(paint: Paint, x: Float, y: Float, text: () -> Unit) {
    add(40)
    add(x)
    add(y)
    text()
    addText(paint)
  }

  override fun drawText(text: String, x: Float, y: Float, paint: Paint) =
    drawText(paint, x, y) { add(text, 0, text.length) }

  override fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: Paint) =
    drawText(paint, x, y) { add(text, start, end) }

  override fun drawText(
    text: CharSequence,
    start: Int,
    end: Int,
    x: Float,
    y: Float,
    paint: Paint,
  ) = drawText(paint, x, y) { add(text, start, end) }

  override fun drawText(text: CharArray, index: Int, count: Int, x: Float, y: Float, paint: Paint) =
    drawText(paint, x, y) { add(text, index, count) }

  /** The letters around a run, and its direction, change the shapes of those in it. */
  private fun addRun(start: Int, end: Int, contextStart: Int, contextEnd: Int, isRtl: Boolean) {
    add(start)
    add(end)
    add(contextStart)
    add(contextEnd)
    add(isRtl)
  }

  override fun drawTextRun(
    text: CharArray,
    index: Int,
    count: Int,
    contextIndex: Int,
    contextCount: Int,
    x: Float,
    y: Float,
    isRtl: Boolean,
    paint: Paint,
  ) = drawText(paint, x, y) {
    add(text, contextIndex, contextCount)
    addRun(index, index + count, contextIndex, contextIndex + contextCount, isRtl)
  }

  override fun drawTextRun(
    text: CharSequence,
    start: Int,
    end: Int,
    contextStart: Int,
    contextEnd: Int,
    x: Float,
    y: Float,
    isRtl: Boolean,
    paint: Paint,
  ) = drawText(paint, x, y) {
    add(text, contextStart, contextEnd)
    addRun(start, end, contextStart, contextEnd, isRtl)
  }

  override fun drawTextRun(
    text: MeasuredText,
    start: Int,
    end: Int,
    contextStart: Int,
    contextEnd: Int,
    x: Float,
    y: Float,
    isRtl: Boolean,
    paint: Paint,
  ) = drawText(paint, x, y) {
    add(text)
    addRun(start, end, contextStart, contextEnd, isRtl)
  }

  override fun drawTextOnPath(text: String, path: Path, h: Float, v: Float, paint: Paint) =
    drawText(paint, h, v) {
      add(path)
      add(text, 0, text.length)
    }

  override fun drawTextOnPath(
    text: CharArray,
    index: Int,
    count: Int,
    path: Path,
    h: Float,
    v: Float,
    paint: Paint,
  ) = drawText(paint, h, v) {
    add(path)
    add(text, index, count)
  }

  @RequiresApi(Build.VERSION_CODES.S)
  override fun drawGlyphs(
    glyphs: IntArray,
    glyphOffset: Int,
    positions: FloatArray,
    positionOffset: Int,
    count: Int,
    font: Font,
    paint: Paint,
  ) = drawText(paint, 0f, 0f) {
    for (i in glyphOffset until glyphOffset + count) add(glyphs[i])
    add(positions, positionOffset, count * 2)
    add(font)
  }

  fun giveUp() {
    imprecise = true
  }

  override fun drawVertices(
    mode: VertexMode,
    vertexCount: Int,
    verts: FloatArray,
    vertOffset: Int,
    texs: FloatArray?,
    texOffset: Int,
    colors: IntArray?,
    colorOffset: Int,
    indices: ShortArray?,
    indexOffset: Int,
    indexCount: Int,
    paint: Paint,
  ) = draw(42, paint) {
    add(mode)
    add(verts, vertOffset, vertexCount)
    texs?.let { add(it, texOffset, vertexCount) }
    // Two values make a vertex, which has one color.
    colors?.let { add(it, colorOffset, vertexCount / 2) }
    indices?.let { for (i in indexOffset until indexOffset + indexCount) add(it[i].toInt()) }
  }

  override fun drawBitmapMesh(
    bitmap: Bitmap,
    meshWidth: Int,
    meshHeight: Int,
    verts: FloatArray,
    vertOffset: Int,
    colors: IntArray?,
    colorOffset: Int,
    paint: Paint?,
  ) = draw(43, paint) {
    val vertices = (meshWidth + 1) * (meshHeight + 1)
    add(bitmap)
    add(meshWidth)
    add(verts, vertOffset, vertices * 2)
    colors?.let { add(it, colorOffset, vertices) }
  }

  @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
  override fun drawMesh(mesh: Mesh, blendMode: BlendMode?, paint: Paint) = giveUp()

  override fun drawRegion(region: Region, paint: Paint) = draw(44, paint) {
    add(region.boundaryPath)
  }

  override fun clipShader(shader: Shader) {
    add(46)
    add(shader)
  }

  override fun clipOutShader(shader: Shader) {
    add(47)
    add(shader)
  }

  override fun concat(m: Matrix44?) = giveUp()

  // What a picture shows cannot be read back.
  override fun drawPicture(picture: Picture) = draw(45, null) { addType(picture) }

  override fun drawPicture(picture: Picture, dst: Rect) = draw(45, null) {
    addType(picture)
    add(dst)
  }

  override fun drawPicture(picture: Picture, dst: RectF) = draw(45, null) {
    addType(picture)
    add(dst)
  }

  override fun drawRenderNode(renderNode: RenderNode) {
    needsHardware = true
    giveUp()
  }

  @Deprecated("Deprecated in Java")
  override fun drawPosText(text: String, pos: FloatArray, paint: Paint) = drawText(paint, 0f, 0f) {
    add(text, 0, text.length)
    add(pos, 0, text.length * 2)
  }

  @Deprecated("Deprecated in Java")
  override fun drawPosText(text: CharArray, index: Int, count: Int, pos: FloatArray, paint: Paint) =
    drawText(paint, 0f, 0f) {
      add(text, index, count)
      add(pos, 0, count * 2)
    }

  private companion object {
    /** In pixels. A path that moves less looks the same. */
    const val PATH_ERROR = 0.25f

    /** How far rounding may move a layer. */
    const val ROUNDING = 0.01f
  }
}

/**
 * A shader cannot be read back, and a gradient made inside a draw lambda is a new object each time. So
 * this draws a new one into a few pixels and hashes those.
 */
private class ShaderSamples {
  private val known = java.util.WeakHashMap<Shader, Int>()
  private val bitmap by lazy(LazyThreadSafetyMode.NONE) {
    Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
  }
  private val pixels = IntArray(SIZE * SIZE)

  fun hashOf(shader: Shader, width: Int, height: Int): Int = known.getOrPut(shader) {
    try {
      bitmap.eraseColor(0)
      Canvas(bitmap).run {
        scale(SIZE.toFloat() / width, SIZE.toFloat() / height)
        drawPaint(Paint().apply { this.shader = shader })
      }
      bitmap.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
      pixels.contentHashCode()
    } catch (_: IllegalArgumentException) {
      // A shader of a hardware bitmap does not draw here.
      System.identityHashCode(shader)
    }
  }

  private companion object {
    const val SIZE = 32
  }
}
