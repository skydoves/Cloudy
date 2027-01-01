# Migrate from 1.0.0-alpha01

> What to change when you move from 1.0.0-alpha01 to 1.0.0.

Page: https://skydoves.github.io/Cloudy/reference/migrate-alpha01/

Upgrade directly to 1.0.0. [Rebuild affected libraries](https://skydoves.github.io/Cloudy/reference/migrate.md#compiled-libraries) before rebuilding your app.

## Blur and liquid glass

Outside the shader API, `1.0.0-alpha01` still has the names and pixel lengths of 0.7.x. So you change the same things as someone who comes from 0.7.x:

- [Lengths in Dp](https://skydoves.github.io/Cloudy/reference/migrate.md#lengths-in-dp)
- [Blur on Android 11 and lower](https://skydoves.github.io/Cloudy/reference/migrate.md#blur-on-android-11-and-lower)
- [Blur states](https://skydoves.github.io/Cloudy/reference/migrate.md#blur-states)
- [Liquid glass names](https://skydoves.github.io/Cloudy/reference/migrate.md#liquid-glass-names)

The rest of this page is only for code that uses `Modifier.mirage`. The shader API is experimental, so the old names are gone and not deprecated.

## Shader API names

Update the imports too.

| 1.0.0-alpha01 | Now |
| --- | --- |
| `MirageShader.composite`, `CompositeShader` | `MirageShader.imageFilter`, `ImageFilterShader` |
| `MirageShader.colorize`, `ColorizeShader` | `MirageShader.colorFilter`, `ColorFilterShader` |
| `MirageShaders` | Removed: see [Moving from MirageShaders](https://skydoves.github.io/Cloudy/reference/migrate.md#moving-from-mirageshaders) |
| `RainyWindowOptic`, `RainyWindowParams` | Removed, with no replacement |
| `MirageParams`, `MirageLensParams` | `ShaderUniforms`, `MirageLensUniforms` |
| `paramsFactory` argument | `uniformsFactory` |
| `params` argument of `filter` and `overlay` | `uniforms` |
| `mirage(sky, clock, enabled, { … })`, with the block inside the parentheses | Write the block after them. `fallback` now comes before it |
| `UFloat`, `UOffset`, `USize` | `UniformFloat`, `UniformOffset`, `UniformSize` |
| `UInt1`, `UVec3`, `UVec4` | `UniformInt1`, `UniformVec3`, `UniformVec4` |
| `UFloatArray`, `UColor`, `UTexture` | `UniformFloatArray`, `UniformColor`, `UniformTexture` |
| `iLight` uniform | `lightDir` |
| `chromatic*` uniforms | `thinFilm*`, in the [ThinFilm example](https://github.com/skydoves/Cloudy/blob/main/docs/src/wasmJsMain/kotlin/docs/example/ThinFilm.kt) |
| `MirageDiagnosticCode.CONTENT_IN_COLORIZE` | `CONTENT_NOT_AVAILABLE` |

`lensCenter` and `lensSize` keep their names. In the source text of a shader, `boxRoundedSDF` is now `sdRoundedBox`.

`MirageScope` is now a sealed interface. An app that implements it no longer compiles; call `Modifier.mirage` and use the scope of its block instead.

## Shaders written in Kotlin

You can now write a shader as a lambda inside `mirage { }`, which brings its own values and needs no class. See [Your first shader](https://skydoves.github.io/Cloudy/shaders/first-shader.md). The form with a class stays, and the rest of this section is about it.

These names changed for the body of a shader:

| 1.0.0-alpha01 | Now |
| --- | --- |
| `{ xy -> sampleContent(xy) }` | `{ content, xy -> content.eval(xy) }` |
| `color.rgb = …`, `color.a = …` | `color = color.copy(rgb = …)`, `color = color.copy(a = …)` |
| `UBool` | `Bool` |
| `LocalFloat1`, `LocalFloat2`, `LocalHalf4` | `ShaderLocal` |
| `Float1Type`, `Half4Type` and the other type tokens | `Float1`, `Half4` and so on |
| `ShaderFunction1` to `ShaderFunction5` | A Kotlin function type, such as `(Float1) -> Half4` |
| `boxRoundedSDF` | `sdRoundedBox` |
| `signSelect(v)` | `select(v.greaterThanEqual(0f), float1(1f), float1(-1f))` |
| `processColor`, `lensNormalDirection`, `foilHash` | Removed: copy the code that you need into a `shaderFunction` |

If one assignment reads the result of the one before it, such as `color.rgb = …` and then `color.a = color.rgb.r`, use two `copy` calls. A helper that changed its `Half4` argument now has to return the new color.

A body that you pass in a variable now needs its name, because `contentBlur` and `colorMatrix` come before it. Write `body = body` in `MirageShader.imageFilter("name", ::Uniforms, body = body)`, and the same in `colorFilter`. For an `imageFilter`, the type of the variable is now `Uniforms.(ContentScope, Float2) -> Half4`. A body in braces after the call stays as it is.

A helper that reads the content takes it as an argument:

```kotlin
fun shifted(content: ContentScope, xy: Float2): Half4 = content.eval(xy + float2(4f, 0f))
```

In a shader body, `clamp` of a `Half1` now returns a `Half1` instead of a `Float1`. Write `float1(clamp(v, 0f, 1f))` where you need a `Float1`.

### Changes that the compiler does not find

- **A value keeps the color it was read with.** After `val old = pixel`, a later `pixel = …` no longer changes `old`. A shader that relied on the change draws another picture.
- **`If` and `loop` need an effect.** A block that neither writes to a `local` from outside it nor has a `guard` now throws. It usually assigned to an ordinary Kotlin variable, which ignored the condition: declare the variable with `var c by local(…)`.
- **A value stays in its block and function.** A `shaderFunction` that uses `xy` or a `local` of the shader now throws with an explanation. Before, the shader failed to compile on the device. Pass the value as a parameter.

### Mistakes that throw now

A mistake that the library finds throws a public `MirageShaderException`, which is still an `IllegalArgumentException`. [Errors](https://skydoves.github.io/Cloudy/shaders/language.md#errors) lists all of them and when they throw. These used to draw a wrong picture, or failed only when the shader was drawn:

- **Uniforms of another object.** A body reads only the uniforms of its receiver. Those of another `ShaderUniforms` object, even one of the same class, were read as whichever uniform has the same position.
- **A division by the number 0**, in any component, such as `xy / float2(1f, 0f)`. Arithmetic on numbers counts too. Another divisor that turns out to be zero, such as `max(0f, 0f)`, is not checked.
- **A number that is NaN or infinite.**
- **`==` between two shader values or int uniforms.** It compared the Kotlin objects. Use `equalTo`, for int uniforms on their `toFloat1()`.
- **The `value` of a uniform in a body.** Use the uniform itself.
- **Names that the shader languages cannot read:** a uniform or a `shaderFunction` with letters other than A to Z, a name in backticks with a space, `sk_FragCoord`, or two uniforms with one name. A private property of a superclass counts as well.
- **Two different shader functions with one name.** The second one was ignored.
- **A `loop` whose `maxIterations` is not from 1 to 99,999,** and a `guard` in a shader function that does not return a `Half4`.

More names are reserved now: those that the shader language already uses, such as `distance` or `sign`, and `_mirageContentSize` and `_mirageReadContent`, which Cloudy uses on Android 13 and 14. Rename a uniform or a `shaderFunction` that has one.

An array uniform without elements now throws an `IllegalArgumentException` too.

## Edges on Android 10 to 14

A shader that reads outside the content can look different there. See [Edges on Android 10 to 14](https://skydoves.github.io/Cloudy/reference/migrate.md#edges-on-android-10-to-14).
