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
package com.skydoves.cloudy

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/**
 * Stable holder for the Liquid Glass specular light direction (screen-space, y-down).
 *
 * The stable holder identity (vs. a raw [Offset]) lets a high-frequency source invalidate
 * only the draw, not the composition. Create a static light with the [LiquidGlassLight]
 * factory, or a motion-driven one with `rememberGyroLightSource`.
 *
 * Read [direction] to light your own drawing with the same light as the glass:
 *
 * ```kotlin
 * @OptIn(ExperimentalLiquidGlassMotion::class)
 * val light = rememberGyroLightSource()
 *
 * Canvas(Modifier.size(200.dp)) {
 *   val length = light.direction.getDistance()
 *   if (length > 0f) {
 *     val toLight = light.direction / length
 *     drawCircle(Color.White, radius = 8.dp.toPx(), center = center + toLight * 80.dp.toPx())
 *   }
 * }
 * ```
 *
 * @see rememberGyroLightSource
 * @see rememberTransformLightSource
 * @see LiquidGlassDefaults.Light
 */
@Stable
public class LiquidGlassLight internal constructor(internal val directionState: State<Offset>) {
  /**
   * The direction from the lit surface toward the light, in the axes of the screen content: x grows
   * to the right and y grows down, so `Offset(0f, -1f)` is a light above.
   *
   * Only the direction has a meaning. The length is not in pixels and is not always 1, so normalize
   * the value before you use it. It can be zero, so check the length first.
   *
   * A light that does not move keeps the direction it was created with. A light from
   * `rememberGyroLightSource` stays at its `base` wherever it reads no sensor: when it is disabled,
   * with reduced motion, below Android 13, on desktop and web, and on a device without the sensor.
   *
   * This reads snapshot state. Read it while drawing, and a new direction draws again without a
   * recomposition. A read in a composable function recomposes that function on every change, which
   * can be many times per second for a light that follows a sensor.
   */
  public val direction: Offset get() = directionState.value
}

/**
 * Creates a static (fixed) [LiquidGlassLight] pointing in [direction].
 *
 * Wrap inline calls in `remember` (or use [LiquidGlassDefaults.Light]) so the holder
 * identity stays stable across recompositions.
 *
 * @param direction Screen-space light direction (y-down). Magnitude is irrelevant; the
 *   shader normalizes it.
 */
public fun LiquidGlassLight(direction: Offset): LiquidGlassLight =
  LiquidGlassLight(mutableStateOf(direction))

/**
 * Specular highlight of the Liquid Glass lens, lit by the `light` source.
 *
 * Exposes the two values a caller usually wants: brightness ([intensity]) and focus ([sharpness]).
 * The remaining shader terms are fixed. For other terms, write a shader for [Modifier.mirage].
 *
 * Intentionally not a `data class`: the internal constructor and hand-written `equals`/
 * `hashCode` let new properties be added without breaking ABI.
 *
 * Construct with the [LiquidGlassSpecular] factory; defaults are [LiquidGlassDefaults.Specular].
 *
 * @property intensity Peak highlight brightness, roughly `0..1` (screen-blended, so it stays
 *   `<= 1.0`). `0` disables the highlight. Maps to the shader's `specStrength`.
 * @property sharpness Specular exponent of the rim highlight. Higher = a tighter highlight; lower =
 *   a broader one. Maps to the shader's `specPower`.
 *
 * @see LiquidGlassDefaults.Specular
 * @see LiquidGlassDefaults.NoSpecular
 */
@Immutable
public class LiquidGlassSpecular internal constructor(
  public val intensity: Float,
  public val sharpness: Float,
) {
  override fun equals(other: Any?): Boolean = this === other ||
    (other is LiquidGlassSpecular && intensity == other.intensity && sharpness == other.sharpness)

  override fun hashCode(): Int {
    // Normalize -0.0f to 0.0f: it compares == in equals() but Float.hashCode() hashes its bits.
    val i = if (intensity == 0f) 0f else intensity
    val s = if (sharpness == 0f) 0f else sharpness
    return i.hashCode() * 31 + s.hashCode()
  }

  override fun toString(): String =
    "LiquidGlassSpecular(intensity=$intensity, sharpness=$sharpness)"

  public companion object {
    /**
     * Creates a [LiquidGlassSpecular].
     *
     * A companion `invoke` rather than a top-level factory: the internal constructor has the
     * same `(Float, Float)` signature, so a top-level factory would be a conflicting overload.
     *
     * @param intensity Peak highlight brightness (`0..1`). `0` disables the highlight.
     *   Default: [LiquidGlassDefaults.SPECULAR_INTENSITY].
     * @param sharpness Specular exponent; higher = tighter highlight.
     *   Default: [LiquidGlassDefaults.SPECULAR_SHARPNESS].
     */
    public operator fun invoke(
      intensity: Float = LiquidGlassDefaults.SPECULAR_INTENSITY,
      sharpness: Float = LiquidGlassDefaults.SPECULAR_SHARPNESS,
    ): LiquidGlassSpecular = LiquidGlassSpecular(intensity, sharpness)
  }
}

/**
 * Full specular tuning (internal). The public surface exposes only [intensity]/[sharpness] via
 * [LiquidGlassSpecular]; the extra knobs are reachable through the experimental
 * [Modifier.liquidGlassTuned]. [writeUniforms] writes all knobs on each draw.
 *
 * @property intensity peak highlight brightness (screen-blended; stays `<= 1.0`).
 * @property sharpness rim/back lobe sharpness (Blinn).
 * @property rimMix body↔rim crossfade: `0` = pure body sheen, `1` = pure rim glint.
 * @property lightZ fake-3D light z-height; tilts the synthesized bevel normal toward the viewer.
 * @property domeFrac bevel depth as a fraction of the lens half-extent; `> 1` removes the static
 *   dead-core.
 * @property bodyPower body-sheen lobe sharpness (broad, gentle ramp).
 * @property bodyGain body-sheen intensity scale.
 * @property focalK moving-hotspot offset toward the light, as a fraction of the lens half-extent.
 *   Drives the highlight sweep on both axes: pool center is `lensCenter + lightVec * (minHalf * focalK)`.
 * @property poolFrac focal-pool radius as a fraction of the lens half-extent; smaller = tighter.
 * @property poolGain focal-pool peak scale (multiplies `intensity`); the dominant visible term at
 *   the default [rimMix].
 */
@Immutable
internal data class SpecularTuning(
  val intensity: Float = LiquidGlassDefaults.SPECULAR_INTENSITY,
  val sharpness: Float = LiquidGlassDefaults.SPECULAR_SHARPNESS,
  // Biased toward the body so the moving focal pool, not the thin rim, carries the visible motion.
  val rimMix: Float = 0.4f,
  val lightZ: Float = 0.55f,
  val domeFrac: Float = 1.15f,
  val bodyPower: Float = 2.5f,
  val bodyGain: Float = 0.6f,
  val focalK: Float = 0.55f,
  val poolFrac: Float = 0.7f,
  val poolGain: Float = 1.3f,
)

/** Widens a public [LiquidGlassSpecular] into the internal [SpecularTuning] (extra knobs default). */
internal fun LiquidGlassSpecular.toTuning(): SpecularTuning =
  SpecularTuning(intensity = intensity, sharpness = sharpness)

/**
 * Default values for the Liquid Glass effect.
 */
public object LiquidGlassDefaults {

  /** Selects a subtle 1.03x zoom on Android API 23-32 and 1x on shader platforms. */
  public const val ZOOM: Float = 0f

  /** Default lens size. */
  public val LensSize: DpSize = DpSize(130.dp, 130.dp)

  /** Default corner radius for the lens shape. */
  public val CornerRadius: Dp = 20.dp

  /** Default refraction height, as a fraction of half the shorter side of the lens. */
  public const val REFRACTION_HEIGHT: Float = 0.25f

  /** Default refraction amount, as a fraction of half the shorter side of the lens. */
  public const val REFRACTION_AMOUNT: Float = 0.25f

  /** Default dispersion (chromatic aberration) strength. */
  public const val DISPERSION: Float = 0.0f

  /** Default saturation. 1.0 = normal, <1.0 = desaturated, >1.0 = oversaturated. */
  public const val SATURATION: Float = 1.0f

  /** Default contrast. 1.0 = normal, <1.0 = less contrast, >1.0 = more contrast. */
  public const val CONTRAST: Float = 1.0f

  /** Default tint color (transparent = no tint). */
  public val TINT: Color = Color.Transparent

  /** Default rim width. */
  public val RimWidth: Dp = 1.5.dp

  /**
   * Default specular light direction (screen-space, y-down). Unnormalized; the shader applies
   * `normalize(lightDir)`. Reproduces the old fixed light's direction, but the highlight is a new
   * multi-term specular model, so the visuals differ from pre-1.x.
   */
  public val LIGHT_DIR: Offset = Offset(-1f, -1f)

  /**
   * Default fixed light — reuses the pre-motion light direction. Singleton; do not reassign.
   */
  public val Light: LiquidGlassLight = LiquidGlassLight(LIGHT_DIR)

  /** Default peak brightness of the specular highlight. Screen-blended, so it stays `<= 1.0`. */
  public const val SPECULAR_INTENSITY: Float = 0.7f

  /** Default specular exponent of the rim highlight. */
  public const val SPECULAR_SHARPNESS: Float = 10.0f

  /** Default specular highlight. Singleton; do not reassign. */
  public val Specular: LiquidGlassSpecular =
    LiquidGlassSpecular(SPECULAR_INTENSITY, SPECULAR_SHARPNESS)

  /**
   * Turns the specular highlight off (zero intensity). Singleton; do not reassign.
   * Sharpness is a harmless `1.0` since the highlight is scaled to zero regardless.
   */
  public val NoSpecular: LiquidGlassSpecular = LiquidGlassSpecular(0f, 1f)

  /** Minimum Android API level required for the full liquid glass effect. */
  public const val MIN_ANDROID_API_FULL: Int = 33

  /** Minimum Android API level for fallback support. */
  public const val MIN_ANDROID_API_FALLBACK: Int = 23

  /** The default lens size when it was measured in pixels. */
  @Deprecated(
    "Use LensSize, which is in Dp.",
    ReplaceWith("LiquidGlassDefaults.LensSize", "com.skydoves.cloudy.LiquidGlassDefaults"),
  )
  public val LENS_SIZE: Size = Size(350f, 350f)

  /** The default corner radius when it was measured in pixels. */
  @Deprecated(
    "Use CornerRadius, which is in Dp.",
    ReplaceWith("LiquidGlassDefaults.CornerRadius", "com.skydoves.cloudy.LiquidGlassDefaults"),
  )
  public const val CORNER_RADIUS: Float = 50f

  /** The default rim width when it was measured in pixels. */
  @Deprecated(
    "Use RimWidth, which is in Dp.",
    ReplaceWith("LiquidGlassDefaults.RimWidth", "com.skydoves.cloudy.LiquidGlassDefaults"),
  )
  public const val RIM_WIDTH: Float = 4f

  /** Replaced by [RimWidth], which is a width. `0.2` was 4 pixels. */
  @Deprecated("Replaced by RimWidth, a width in Dp. An edge value times 20 is its width in pixels.")
  public const val EDGE: Float = 0.2f

  /** Renamed to [REFRACTION_HEIGHT]. */
  @Deprecated(
    "Renamed to REFRACTION_HEIGHT.",
    ReplaceWith(
      "LiquidGlassDefaults.REFRACTION_HEIGHT",
      "com.skydoves.cloudy.LiquidGlassDefaults",
    ),
  )
  public const val REFRACTION: Float = REFRACTION_HEIGHT

  /** Renamed to [REFRACTION_AMOUNT]. */
  @Deprecated(
    "Renamed to REFRACTION_AMOUNT.",
    ReplaceWith(
      "LiquidGlassDefaults.REFRACTION_AMOUNT",
      "com.skydoves.cloudy.LiquidGlassDefaults",
    ),
  )
  public const val CURVE: Float = REFRACTION_AMOUNT

  /** Renamed to [SPECULAR_INTENSITY]. */
  @Deprecated(
    "Renamed to SPECULAR_INTENSITY.",
    ReplaceWith(
      "LiquidGlassDefaults.SPECULAR_INTENSITY",
      "com.skydoves.cloudy.LiquidGlassDefaults",
    ),
  )
  public const val GLOW_INTENSITY: Float = SPECULAR_INTENSITY

  /** Renamed to [SPECULAR_SHARPNESS]. */
  @Deprecated(
    "Renamed to SPECULAR_SHARPNESS.",
    ReplaceWith(
      "LiquidGlassDefaults.SPECULAR_SHARPNESS",
      "com.skydoves.cloudy.LiquidGlassDefaults",
    ),
  )
  public const val GLOW_SHARPNESS: Float = SPECULAR_SHARPNESS

  /** Renamed to [Specular]. */
  @Suppress("DEPRECATION")
  @Deprecated(
    "Renamed to Specular.",
    ReplaceWith("LiquidGlassDefaults.Specular", "com.skydoves.cloudy.LiquidGlassDefaults"),
  )
  public val Glow: LiquidGlassGlow = LiquidGlassGlow(SPECULAR_INTENSITY, SPECULAR_SHARPNESS)

  /** Renamed to [NoSpecular]. */
  @Suppress("DEPRECATION")
  @Deprecated(
    "Renamed to NoSpecular.",
    ReplaceWith("LiquidGlassDefaults.NoSpecular", "com.skydoves.cloudy.LiquidGlassDefaults"),
  )
  public val NoGlow: LiquidGlassGlow = LiquidGlassGlow(0f, 1f)
}

/**
 * Applies a cross-platform Liquid Glass effect to the content.
 *
 * This modifier creates an interactive glass lens effect that distorts the dynamic content
 * beneath it in real-time. The effect uses SDF (Signed Distance Field) for crisp edges,
 * normal-based refraction, and chromatic dispersion.
 *
 * **Note:** For blur effects, use [Modifier.cloudy] separately. This modifier focuses on
 * the lens distortion effect and can be combined with Cloudy's blur for a complete
 * frosted glass look.
 *
 * **Refraction-only:** for pure refraction without the specular highlight, pass
 * `specular = LiquidGlassDefaults.NoSpecular`.
 *
 * ## Platform Behavior
 *
 * | Platform | Implementation | Features |
 * |----------|----------------|----------|
 * | Android API 33+ | RuntimeShader (AGSL) | Full effect |
 * | Android API 23-32 | Fallback | Zoom + color overlays + rim (no refraction/dispersion) |
 * | iOS/macOS/Desktop | Skia RuntimeEffect (SKSL) | Full effect |
 *
 * ## Example Usage
 *
 * ```kotlin
 * var lensCenter by remember { mutableStateOf(Offset(100f, 100f)) }
 *
 * Box(
 *   modifier = Modifier
 *     .fillMaxSize()
 *     .pointerInput(Unit) {
 *       detectDragGestures { change, _ ->
 *         lensCenter = change.position
 *       }
 *     }
 *     .cloudy(radius = 6.dp) // Use Cloudy for blur
 *     .liquidGlass(
 *       lensCenter = lensCenter,
 *       lensSize = DpSize(130.dp, 130.dp),
 *       cornerRadius = 20.dp,
 *       refractionHeight = 0.25f,
 *       refractionAmount = 0.25f,
 *     )
 * ) {
 *   Image(painter = painterResource(R.drawable.photo), ...)
 * }
 * ```
 *
 * @param lensCenter The current position of the glass lens center, in pixels of the content like the
 *   pointer positions that usually drive it.
 *
 * @param lensSize The size of the lens (width, height).
 *   Default: [LiquidGlassDefaults.LensSize] (130.dp x 130.dp).
 *
 * @param cornerRadius The corner radius of the rounded rectangle lens shape.
 *   Use higher values for more rounded corners, or set to half of lensSize for circular.
 *   Default: [LiquidGlassDefaults.CornerRadius] (20.dp).
 *
 * @param refractionHeight Width of the band along the lens edge where content is refracted, measured
 *   inward from the edge as a fraction of half the shorter side of the lens. At 1 the band reaches
 *   the center; inside the band's inner edge the content is not displaced.
 *   Setting to 0 turns refraction off. No-op on Android API < 33.
 *   Default: [LiquidGlassDefaults.REFRACTION_HEIGHT] (0.25).
 *
 * @param refractionAmount How far refraction displaces content at the lens edge, as a fraction of
 *   half the shorter side of the lens. The displacement falls to 0 across [refractionHeight].
 *   Setting to 0 turns refraction off. No-op on Android API < 33.
 *   Default: [LiquidGlassDefaults.REFRACTION_AMOUNT] (0.25).
 *
 * @param dispersion The chromatic dispersion (aberration) intensity.
 *   Controls the RGB channel separation that creates the prism-like effect.
 *   No-op on Android API < 33.
 *   Default: [LiquidGlassDefaults.DISPERSION] (0.0).
 *
 * @param saturation Color saturation adjustment. 1.0 = normal.
 *   Works on all platforms including fallback.
 *   Default: [LiquidGlassDefaults.SATURATION] (1.0).
 *
 * @param contrast Adjusts the difference between light and dark areas.
 *   1.0 = normal, >1.0 = more contrast, <1.0 = less contrast.
 *   Default: [LiquidGlassDefaults.CONTRAST] (1.0).
 *
 * @param tint Optional color tint to apply over the glass effect.
 *   Use Color.Transparent for no tint.
 *   Default: [LiquidGlassDefaults.TINT] (Transparent).
 *
 * @param rimWidth Width of the lit rim along the lens edge. With the shader, the rim
 *   highlight fades to nothing over this distance, measured inward from the edge, and [specular]
 *   sets its brightness. On Android API < 33 it is the width of a translucent white stroke centered
 *   on the edge. 0 draws no rim; to remove the whole highlight, pass
 *   [LiquidGlassDefaults.NoSpecular] as [specular].
 *   Default: [LiquidGlassDefaults.RimWidth] (1.5.dp).
 *
 * @param light The specular light source driving the rim highlight. Defaults to a fixed
 *   light ([LiquidGlassDefaults.Light]) that reproduces the previous behavior. Pass a
 *   motion-driven source from `rememberGyroLightSource` to make the highlight sweep as the
 *   device tilts. No-op on Android API < 33 (the fallback path has no shader).
 *
 * @param specular Brightness ([LiquidGlassSpecular.intensity]) and focus
 *   ([LiquidGlassSpecular.sharpness]) of the specular highlight. Use
 *   [LiquidGlassDefaults.NoSpecular] to remove it.
 *   No-op on Android API < 33 (the fallback path has no shader).
 *   Default: [LiquidGlassDefaults.Specular].
 *
 * @param enabled If false, disables the effect and returns the original modifier.
 *
 * @param zoom Magnification of the content inside the lens, pivoted on [lensCenter].
 *   [LiquidGlassDefaults.ZOOM] (0) selects 1.03 on Android API 23-32 and 1 on shader platforms.
 *   Pass 1 to disable magnification, or a positive finite value to override it on any platform.
 *   Values below 1 zoom out and may expose transparent pixels outside the content bounds.
 *   The lens outline and lighting are not scaled. This modifier transforms its own content;
 *   place foreground controls outside that content layer to keep them unscaled.
 *   On Android API 31-32, any other value than 1 moves a [Sky]'s overlays from the live GPU blur to a
 *   bitmap capture when this modifier is inside that sky and has one of those overlays in its content.
 *
 * @return A [Modifier] with the Liquid Glass effect applied.
 *
 * @see LiquidGlassDefaults
 * @see cloudy
 */
public fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: DpSize = LiquidGlassDefaults.LensSize,
  cornerRadius: Dp = LiquidGlassDefaults.CornerRadius,
  refractionHeight: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  refractionAmount: Float = LiquidGlassDefaults.REFRACTION_AMOUNT,
  dispersion: Float = LiquidGlassDefaults.DISPERSION,
  saturation: Float = LiquidGlassDefaults.SATURATION,
  contrast: Float = LiquidGlassDefaults.CONTRAST,
  tint: Color = LiquidGlassDefaults.TINT,
  rimWidth: Dp = LiquidGlassDefaults.RimWidth,
  light: LiquidGlassLight = LiquidGlassDefaults.Light,
  specular: LiquidGlassSpecular = LiquidGlassDefaults.Specular,
  enabled: Boolean = true,
  zoom: Float = LiquidGlassDefaults.ZOOM,
): Modifier {
  requireFinite("lensSize.width", lensSize.width)
  requireFinite("lensSize.height", lensSize.height)
  requireFinite("cornerRadius", cornerRadius)
  requireFinite("rimWidth", rimWidth)
  return liquidGlassImpl(
    LiquidGlassParams(
      lensCenter = lensCenter,
      lensSize = lensSize,
      cornerRadius = cornerRadius,
      refractionHeight = refractionHeight,
      refractionAmount = refractionAmount,
      dispersion = dispersion,
      saturation = saturation,
      contrast = contrast,
      tint = tint,
      rimWidth = rimWidth,
      light = light,
      tuning = specular.toTuning(),
      zoom = resolveLiquidGlassZoom(zoom),
    ),
    enabled = enabled,
  )
}

private fun requireFinite(name: String, length: Dp) {
  require(length.value.isFinite()) { "$name must be finite, but was $length" }
}

/** Whether this device draws the glass without a shader. */
internal expect val liquidGlassUsesFallback: Boolean

internal expect fun Modifier.liquidGlassImpl(params: LiquidGlassParams, enabled: Boolean): Modifier

/** [liquidGlass] with lengths in pixels, which make the lens smaller the denser the screen is. */
@Deprecated(
  "Pass lensSize, cornerRadius and rimWidth in Dp. The replacement keeps the pixel lengths; " +
    "for the same lens on every screen pass Dp values. " +
    "A tenth argument written for the 0.7.x edge has to be multiplied by 20 first.",
  ReplaceWith(
    "liquidGlass(lensCenter, with(LocalDensity.current) { lensSize.toDpSize() }, " +
      "with(LocalDensity.current) { cornerRadius.toDp() }, refractionHeight, refractionAmount, " +
      "dispersion, saturation, contrast, tint, with(LocalDensity.current) { rimWidth.toDp() }, " +
      "light, specular, enabled, zoom)",
    "androidx.compose.ui.platform.LocalDensity",
  ),
)
@Composable
public fun Modifier.liquidGlass(
  lensCenter: Offset,
  // Required: with a default here too, a call without a size would match both overloads.
  lensSize: Size,
  cornerRadius: Float = 50f,
  refractionHeight: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  refractionAmount: Float = LiquidGlassDefaults.REFRACTION_AMOUNT,
  dispersion: Float = LiquidGlassDefaults.DISPERSION,
  saturation: Float = LiquidGlassDefaults.SATURATION,
  contrast: Float = LiquidGlassDefaults.CONTRAST,
  tint: Color = LiquidGlassDefaults.TINT,
  rimWidth: Float = 4f,
  light: LiquidGlassLight = LiquidGlassDefaults.Light,
  specular: LiquidGlassSpecular = LiquidGlassDefaults.Specular,
  enabled: Boolean = true,
  zoom: Float = LiquidGlassDefaults.ZOOM,
): Modifier = with(LocalDensity.current) {
  // Not through the Dp version, which rejects the infinite lengths this one always accepted.
  liquidGlassImpl(
    LiquidGlassParams(
      lensCenter = lensCenter,
      lensSize = lensSize.toDpSize(),
      cornerRadius = cornerRadius.toDp(),
      refractionHeight = refractionHeight,
      refractionAmount = refractionAmount,
      dispersion = dispersion,
      saturation = saturation,
      contrast = contrast,
      tint = tint,
      rimWidth = rimWidth.toDp(),
      light = light,
      tuning = specular.toTuning(),
      zoom = resolveLiquidGlassZoom(zoom),
    ),
    enabled = enabled,
  )
}

/** Keeps the entry point that takes a [LiquidGlassGlow] available to already compiled callers. */
@Suppress("DEPRECATION")
@Deprecated(message = "Binary compatibility", level = DeprecationLevel.HIDDEN)
@Composable
public expect fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: Size = LiquidGlassDefaults.LENS_SIZE,
  cornerRadius: Float = LiquidGlassDefaults.CORNER_RADIUS,
  refraction: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  curve: Float = LiquidGlassDefaults.REFRACTION_AMOUNT,
  dispersion: Float = LiquidGlassDefaults.DISPERSION,
  saturation: Float = LiquidGlassDefaults.SATURATION,
  contrast: Float = LiquidGlassDefaults.CONTRAST,
  tint: Color = LiquidGlassDefaults.TINT,
  edge: Float = 0.2f,
  light: LiquidGlassLight = LiquidGlassDefaults.Light,
  glow: LiquidGlassGlow = LiquidGlassDefaults.Glow,
  enabled: Boolean = true,
  zoom: Float = LiquidGlassDefaults.ZOOM,
): Modifier

/** Keeps the pre-zoom entry point available to already compiled callers. */
@Suppress("DEPRECATION")
@Deprecated(message = "Binary compatibility", level = DeprecationLevel.HIDDEN)
@Composable
public expect fun Modifier.liquidGlass(
  lensCenter: Offset,
  lensSize: Size = LiquidGlassDefaults.LENS_SIZE,
  cornerRadius: Float = LiquidGlassDefaults.CORNER_RADIUS,
  refraction: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  curve: Float = LiquidGlassDefaults.REFRACTION_AMOUNT,
  dispersion: Float = LiquidGlassDefaults.DISPERSION,
  saturation: Float = LiquidGlassDefaults.SATURATION,
  contrast: Float = LiquidGlassDefaults.CONTRAST,
  tint: Color = LiquidGlassDefaults.TINT,
  edge: Float = 0.2f,
  light: LiquidGlassLight = LiquidGlassDefaults.Light,
  glow: LiquidGlassGlow = LiquidGlassDefaults.Glow,
  enabled: Boolean = true,
): Modifier

/**
 * Accepts the 0.7.x argument names, so that existing sources keep compiling. A call needs at least
 * one of `refraction`, `curve`, `edge` or `glow` to end up here.
 *
 * [refraction] is now `refractionHeight`, [curve] is `refractionAmount` and [glow] is `specular`.
 * [edge] is now `rimWidth`: it is multiplied by 20 to get pixels, and 0 turns off the whole specular
 * highlight, as it did before.
 */
// Generic only to rank below the current function: when both accept a call, Kotlin prefers the one
// without type parameters, so a call without old names stays unambiguous.
@Suppress("DEPRECATION")
@Deprecated(
  "The arguments were renamed: refraction to refractionHeight, curve to refractionAmount, " +
    "glow to specular. Replace edge with rimWidth, whose width in pixels is edge * 20; for " +
    "edge = 0f, also pass specular = LiquidGlassDefaults.NoSpecular. lensSize, cornerRadius and " +
    "rimWidth are in Dp: convert pixels with LocalDensity. Without a lensSize the new names use " +
    "130.dp instead of 350 pixels.",
)
@Composable
public fun <M : Modifier> M.liquidGlass(
  lensCenter: Offset,
  lensSize: Size = LiquidGlassDefaults.LENS_SIZE,
  cornerRadius: Float = LiquidGlassDefaults.CORNER_RADIUS,
  refraction: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  curve: Float = LiquidGlassDefaults.REFRACTION_AMOUNT,
  dispersion: Float = LiquidGlassDefaults.DISPERSION,
  saturation: Float = LiquidGlassDefaults.SATURATION,
  contrast: Float = LiquidGlassDefaults.CONTRAST,
  tint: Color = LiquidGlassDefaults.TINT,
  edge: Float = 0.2f,
  light: LiquidGlassLight = LiquidGlassDefaults.Light,
  glow: LiquidGlassGlow = LiquidGlassDefaults.Glow,
  enabled: Boolean = true,
  zoom: Float = LiquidGlassDefaults.ZOOM,
): Modifier = liquidGlass(
  lensCenter = lensCenter,
  lensSize = lensSize,
  cornerRadius = cornerRadius,
  refractionHeight = refraction,
  refractionAmount = curve,
  dispersion = dispersion,
  saturation = saturation,
  contrast = contrast,
  tint = tint,
  rimWidth = edgeToRimWidth(edge),
  light = light,
  specular = glow.toSpecular(edge),
  enabled = enabled,
  zoom = zoom,
)

/** Pixels per unit of the former `edge` argument, from the stroke Android API < 33 drew for it. */
private const val RIM_WIDTH_PER_EDGE = 20f

internal fun edgeToRimWidth(edge: Float): Float = edge * RIM_WIDTH_PER_EDGE

/** Resolves the public auto sentinel before it reaches a canvas transform or shader uniform. */
internal fun resolveLiquidGlassZoom(
  zoom: Float,
  fallback: Boolean = liquidGlassUsesFallback,
): Float {
  require(zoom.isFinite() && zoom >= 0f) { "zoom must be finite and >= 0, but was $zoom" }
  return if (zoom == LiquidGlassDefaults.ZOOM) {
    if (fallback) 1.03f else 1f
  } else {
    zoom
  }
}
