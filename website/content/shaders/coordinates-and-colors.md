---
title: Coordinates & Colors
summary: Turn pixel positions into a red and green gradient that fits the box.
section: Shaders
order: 2
status: experimental
---

Replace the modifier in [Swatch](getting-started.md#paint-one-color) with this one.

```kotlin
Modifier.size(240.dp, 160.dp).mirage {
  overlay {
    val uv = xy / resolution
    half4(uv.x, uv.y, 0f, 1f)
  }
}
```

## Read a pixel position

`xy` gives the pixel position from the top left. The x coordinate increases to the right and y increases downward. `resolution` holds the width and height in pixels. Division works component by component, so `uv` runs from about 0 to 1 on each axis.

Red increases to the right. Green increases toward the bottom. Look for black at the top left, red at the top right, green at the bottom left and yellow at the bottom right.

## Change the shape

Change the width from `240.dp` to `120.dp`. The same colors still reach the corners. A circle measured in these coordinates would stretch with the box. The [sunset recipe](shader-recipes.md) uses the height for both axes to keep a glow round.

For translucent colors, multiply the color channels by alpha too. For example, `half4(uv.x, uv.y, 0f, 1f) * 0.5f` halves all four channels. See [premultiplied colors](first-shader.md#colors).

Next, control the missing blue channel with [Uniforms](uniforms.md).
