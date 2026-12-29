package app

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset

/** Splits the color channels, and inverts the colors along a ring. */
fun Modifier.glitch(center: () -> Offset, amount: () -> Float): Modifier = this // TODO

// The effect we use on Android today, as AGSL.
private const val GLITCH_AGSL = """
uniform shader content;
uniform float2 center;
uniform float amount;
uniform float split;  // always 6.0
uniform float radius; // always 50.0

float ring(float2 p, float r) {
    return abs(length(p) - r);
}

half4 main(float2 xy) {
    half4 left = content.eval(xy - float2(split, 0.0));
    half4 here = content.eval(xy);
    half4 right = content.eval(xy + float2(split, 0.0));
    half4 color = half4(left.r, here.g, right.b, here.a);
    half4 before = color;
    if (ring(xy - center, radius) < 8.0) {
        color.rgb = half3(1.0) - color.rgb;
    }
    return mix(before, color, amount);
}
"""
