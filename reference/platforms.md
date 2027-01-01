# Platform support

> What each effect does on each platform and Android version.

Page: https://skydoves.github.io/Cloudy/reference/platforms/

Cloudy runs on Android, iOS, macOS, desktop (JVM) and the web (Wasm). iOS, macOS, desktop and the web draw every effect in full. Android depends on the version:

| Android | [Content blur](https://skydoves.github.io/Cloudy/effects/content-blur.md) | [Backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md) | [Liquid glass](https://skydoves.github.io/Cloudy/effects/liquid-glass.md) | [Shader effects](https://skydoves.github.io/Cloudy/shaders/mirage.md) |
| --- | --- | --- | --- | --- |
| 13 (API 33) and newer | GPU | GPU | Full effect | Full effect |
| 12 and 12L (API 31–32) | GPU | GPU | Zoom, tint and rim. No refraction | Over a `sky`, one filter. Otherwise color filters with a `colorMatrix` |
| 10 and 11 (API 29–30) | CPU | Color, or CPU if you choose it | Zoom, tint and rim. No refraction | Over a `sky`, one filter. Otherwise color filters with a `colorMatrix` |
| 6 to 9 (API 23–28) | CPU | Color, or CPU if you choose it | Zoom, tint and rim. No refraction | Color filters with a `colorMatrix`, such as `Duotone` |

## What draws the effects

| Platform | Blur | Liquid glass and shaders |
| --- | --- | --- |
| Android | `RenderEffect` from Android 12 (API 31). C++ with NEON or SIMD before that | `RuntimeShader` (AGSL) from Android 13 (API 33). Shaders use OpenGL ES 3.0 or `ColorMatrix` on API 29–32 and `ColorMatrix` on API 23–28 |
| iOS, macOS, desktop, web | Skia `BlurEffect` | Skia `RuntimeEffect` (SkSL) |

Cloudy does not use the deprecated `RenderScript`.

## Details for each effect

- [Content blur](https://skydoves.github.io/Cloudy/effects/content-blur.md#platform-support): the state that each platform reports
- [Backdrop blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md#older-android-devices): choose what Android 11 and older show
- [Progressive blur](https://skydoves.github.io/Cloudy/effects/backdrop-blur.md#fade-the-blur-out): needs `BlurFallback.CpuBlur` on Android 11 and older
- [Texture](https://skydoves.github.io/Cloudy/effects/texture.md#platform-support): the shaders that older Android versions can run over a background
- [Liquid glass](https://skydoves.github.io/Cloudy/effects/liquid-glass.md#parameters): the parameters that work without a shader
- [Moving light](https://skydoves.github.io/Cloudy/effects/liquid-glass.md#moving-light): sensors and reduced motion
- [Shader effects](https://skydoves.github.io/Cloudy/shaders/mirage.md#platform-support): the shaders that older Android versions can run

For the versions of Kotlin, Compose and the operating systems, see [Requirements](https://skydoves.github.io/Cloudy/start/quick-start.md#requirements).
