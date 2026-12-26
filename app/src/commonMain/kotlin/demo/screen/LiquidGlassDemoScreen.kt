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
@file:OptIn(com.skydoves.cloudy.ExperimentalLiquidGlassMotion::class)

package demo.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skydoves.cloudy.LiquidGlassDefaults
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.rememberGyroLightSource
import demo.component.DemoCard
import demo.component.DemoDescription
import demo.component.PosterImage
import demo.component.ScrollingDemoScreen
import demo.model.MockUtil
import demo.theme.Dimens

/**
 * Liquid Glass demo screen that showcases the interactive glass lens effect.
 * Users can drag on the image to move the glass lens and adjust parameters with sliders.
 *
 * This demo shows how to combine Cloudy's blur with the Liquid Glass lens effect
 * as two independent, composable modifiers.
 *
 * @param onBackClick Callback when the back button is pressed.
 */
@Composable
fun LiquidGlassDemoScreen(onBackClick: () -> Unit) {
  val poster = remember { MockUtil.getMockPoster() }

  // Cloudy blur parameter (independent from liquid glass)
  var blurRadius by remember { mutableIntStateOf(3) }

  // Liquid Glass effect parameters
  var cornerRadius by remember { mutableFloatStateOf(50f) }
  var refraction by remember { mutableFloatStateOf(0.25f) }
  var curve by remember { mutableFloatStateOf(0.25f) }
  var rimWidth by remember { mutableFloatStateOf(4f) }
  var saturation by remember { mutableFloatStateOf(1.0f) }
  var dispersion by remember { mutableFloatStateOf(0.0f) }

  var zoom by remember { mutableFloatStateOf(LiquidGlassDefaults.ZOOM) }
  var testPattern by remember { mutableStateOf(false) }

  // Lens position
  var lensCenter by remember { mutableStateOf(Offset.Zero) }

  // Gyro-driven specular: tilt the device to sweep the rim highlight (Android 13+ / Skia).
  var gyroEnabled by remember { mutableStateOf(false) }
  val gyroLight = rememberGyroLightSource(enabled = gyroEnabled)

  ScrollingDemoScreen(
    title = "Liquid Glass",
    onBackClick = onBackClick,
    verticalArrangement = Arrangement.Top,
  ) {
    // Glass Preview Card
    DemoCard(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = "Drag to Move Glass Lens",
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Zoom", fontWeight = FontWeight.Medium)
        listOf(
          "Auto" to 0f,
          "1x" to 1f,
          "1.03x" to 1.03f,
          "1.2x" to 1.2f,
        ).forEach { (label, value) ->
          TextButton(onClick = { zoom = value }) {
            Text(
              label,
              fontWeight = if (zoom == value) FontWeight.Bold else FontWeight.Normal,
            )
          }
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Test pattern", modifier = Modifier.weight(1f))
        Switch(checked = testPattern, onCheckedChange = { testPattern = it })
      }

      Spacer(modifier = Modifier.height(Dimens.contentPadding))

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(300.dp)
          .clip(RoundedCornerShape(Dimens.itemSpacing))
          .background(MaterialTheme.colorScheme.surfaceVariant)
          .onSizeChanged { size ->
            // Initialize lens position to center
            if (lensCenter == Offset.Zero) {
              lensCenter = Offset(size.width / 2f, size.height / 2f)
            }
          }
          .pointerInput(Unit) {
            detectDragGestures(
              onDrag = { change, dragAmount ->
                lensCenter += dragAmount
                change.consume()
              },
            )
          }
          // Cloudy blur - independent modifier with full Cloudy API
          .cloudy(radius = if (testPattern) 0.dp else blurRadius.dp)
          // Liquid Glass lens effect - separate from blur
          .liquidGlass(
            lensCenter = lensCenter,
            lensSize = Size(350f, 350f),
            cornerRadius = cornerRadius,
            refractionHeight = refraction,
            refractionAmount = curve,
            rimWidth = rimWidth,
            saturation = saturation,
            dispersion = dispersion,
            zoom = zoom,
            light = if (gyroEnabled) gyroLight else LiquidGlassDefaults.Light,
          ),
      ) {
        if (testPattern) {
          GlassZoomPattern()
        } else {
          PosterImage(poster)
        }
      }
    }

    Spacer(modifier = Modifier.height(24.dp))

    // Blur Slider Card (Cloudy)
    DemoCard {
      CardHeader(title = "Cloudy Blur", subtitle = "Independent blur using Modifier.cloudy()")

      ParameterSlider(
        label = "Radius",
        value = blurRadius.toFloat(),
        onValueChange = { blurRadius = it.toInt() },
        valueRange = 0f..25f,
      )
    }
    Spacer(modifier = Modifier.height(16.dp))

    // Liquid Glass Sliders Card
    DemoCard {
      CardHeader(
        title = "Liquid Glass Lens",
        subtitle = "Lens distortion using Modifier.liquidGlass()",
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Gyro lighting",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Tilt the device to sweep the highlight. Fixed when off, " +
              "unsupported, or Reduce Motion is on.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
          )
        }
        Switch(
          checked = gyroEnabled,
          onCheckedChange = { gyroEnabled = it },
        )
      }

      Spacer(modifier = Modifier.height(8.dp))
      ParameterSlider(
        label = "Shape",
        value = cornerRadius,
        onValueChange = { cornerRadius = it },
        valueRange = 0f..175f,
      )

      ParameterSlider(
        label = "Refraction height",
        value = refraction,
        onValueChange = { refraction = it },
        valueRange = 0f..1f,
      )

      ParameterSlider(
        label = "Refraction amount",
        value = curve,
        onValueChange = { curve = it },
        valueRange = 0f..1f,
      )

      ParameterSlider(
        label = "Rim width (px)",
        value = rimWidth,
        onValueChange = { rimWidth = it },
        valueRange = 0f..48f,
      )

      ParameterSlider(
        label = "Saturation",
        value = saturation,
        onValueChange = { saturation = it },
        valueRange = 0f..2f,
      )

      ParameterSlider(
        label = "Dispersion",
        value = dispersion,
        onValueChange = { dispersion = it },
        valueRange = 0f..2f,
      )
    }

    Spacer(modifier = Modifier.height(24.dp))

    DemoDescription(
      text = "This demo shows Cloudy blur and Liquid Glass as independent, " +
        "composable modifiers. Adjust blur radius separately from lens effects. " +
        "Requires Android 13+ or Skia platforms for full liquid glass effect.",
    )
  }
}

@Composable
private fun CardHeader(title: String, subtitle: String) {
  Text(
    text = title,
    fontSize = 18.sp,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onSurface,
  )
  Spacer(modifier = Modifier.height(8.dp))
  Text(
    text = subtitle,
    fontSize = 12.sp,
    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
  )
  Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun ParameterSlider(
  label: String,
  value: Float,
  onValueChange: (Float) -> Unit,
  valueRange: ClosedFloatingPointRange<Float>,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      fontSize = 14.sp,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.width(80.dp),
    )

    Slider(
      value = value,
      onValueChange = onValueChange,
      valueRange = valueRange,
      modifier = Modifier.weight(1f),
      colors = SliderDefaults.colors(
        thumbColor = MaterialTheme.colorScheme.primary,
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
      ),
    )

    Text(
      text = ((value * 100).toInt() / 100f).toString(),
      fontSize = 12.sp,
      color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
      modifier = Modifier.width(48.dp),
      textAlign = TextAlign.End,
    )
  }
}

/** Local pattern makes small magnification visible without a network image or blur. */
@Composable
private fun GlassZoomPattern() {
  Canvas(modifier = Modifier.fillMaxSize()) {
    drawRect(Color(0xFF10243A))
    val cell = size.width / 12f
    for (column in 0..12) {
      drawLine(
        color = Color(0xFF71BDD9),
        start = Offset(column * cell, 0f),
        end = Offset(column * cell, size.height),
        strokeWidth = 2f,
      )
    }
    for (row in 0..(size.height / cell).toInt()) {
      drawLine(
        color = Color(0xFF71BDD9),
        start = Offset(0f, row * cell),
        end = Offset(size.width, row * cell),
        strokeWidth = 2f,
      )
    }
    drawCircle(Color(0xFFFFBC55), radius = cell * 0.35f, center = center - Offset(cell, 0f))
    drawCircle(Color(0xFFFF6D84), radius = cell * 0.35f, center = center + Offset(cell, 0f))
  }
}
