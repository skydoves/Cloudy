# Language reference

> Conditions, loops, functions, source text and errors in a shader.

API: `MirageShader`  
Status: experimental  
Page: https://skydoves.github.io/Cloudy/shaders/language/

Start with [a solid color](https://skydoves.github.io/Cloudy/shaders/getting-started.md) or [a filter over an image](https://skydoves.github.io/Cloudy/shaders/first-shader.md). See [Shader recipes](https://skydoves.github.io/Cloudy/shaders/shader-recipes.md) for a complete overlay.

## Conditions and loops

A Kotlin `if` cannot test a shader value, because the value is known only when the shader runs. Use these instead:

| To | Write |
| --- | --- |
| Choose between two values | `select(xy.x lessThan 10f, a, b)`, or `branch(…) { a } Else { b }` when a value is expensive |
| Choose between more values | `When { … then { a }; otherwise { b } }` |
| Run statements only for some pixels | `If(…) { … } Else { … }`, which change variables declared with `var c by local(…)` |
| Repeat statements a fixed number of times | A Kotlin `for`. An ordinary `var` can add up its results, unless the `for` is in a block of `If`, `branch`, `When` or `loop` |
| Repeat statements as often as a shader value says | `loop(count, maxIterations) { i -> … }`. The index also reads an array uniform: `weights[i]` |

For the same reason:

- Compare with `equalTo`, not with `==`. Every comparison is also a function: `lessThan(a, b)` is `a lessThan b`.
- Use a uniform itself, not its `value`, in the body of a shader with a `ShaderUniforms` class.

Both mistakes throw a `MirageShaderException`. The exception is `==` after the body has put shader values in a set or a map, which goes unnoticed.

## Functions

Use `shaderFunction` for code that the shader calls in more than one place. List the types of the parameters, and then the type of the result:

```kotlin
val ring by shaderFunction(Float2, Float1, Float1) { p, radius ->
  abs(length(p) - radius)
}
```

A `shaderFunction` cannot use `xy` or a `local` of the shader. Pass the value as a parameter. Each shader records the body once, at the first call, so a Kotlin variable that it reads keeps the value of that moment. Pass a `uniform` or a number that differs between two calls as a parameter too.

Usually an ordinary Kotlin function is enough. Make it an extension of the scope of the body, `ShaderScope` for every kind of shader or `ImageFilterScope` for one that reads the content:

```kotlin
fun ImageFilterScope.shifted(p: Float2): Half4 = content(p + float2(4f, 0f))
```

In the body of a shader with a `ShaderUniforms` class, a function that reads the content takes it as an argument, as `content: ContentScope`.

## Scope and effects

- **A value keeps the color it was read with.** After `val old = pixel`, a later `pixel = …` does not change `old`.
- **`If` and `loop` need an effect.** A block must write to a `local` from outside it, or have a `guard`. Otherwise it throws. An ordinary Kotlin variable does not count. Its assignment runs once, while the shader is recorded, whatever the condition or the number of iterations is. It goes unnoticed in a block that also changes a `local` or has a `guard`, and in a `branch` or a `When`.
- **A value stays in its block and function.**
- **Add up many steps in a `local`.** A Kotlin `var` that a `for` changes again and again becomes one long expression. On a thread with a small stack, a few hundred operations in a row can throw a `StackOverflowError`. Declare it as `var v by local(…)`, and each step becomes a statement of its own.

## Built-in values

| Name | Value |
| --- | --- |
| `resolution` | Size of the content, in pixels. `mirageResolution` in source text and with a `ShaderUniforms` class |
| `mirageTime` | Seconds from the [clock](https://skydoves.github.io/Cloudy/shaders/mirage.md#clock) |
| `mirageDensity` | Pixels per `dp` |

They exist in the compiled shader only if it uses them.

In a `ShaderUniforms` class, an integer uniform is a `UniformInt1`. Read it in the body as a number with `toFloat1()`.

## Source text

The factories that take a `ShaderUniforms` class also take the shader as a string, for one that you already have. AGSL, which Android uses, and SkSL, which the other platforms use, are the same text for most shaders. One string is then enough:

```kotlin
@OptIn(ExperimentalMirage::class)
class TintVignetteUniforms : ShaderUniforms() {
  // The name of the property is the name in the shader
  val tint by uniformColor(Color(0xFF5C6BC0))
  val amount by uniform(0.4f)
  val vignette by uniform(0.6f)
}

@OptIn(ExperimentalMirage::class)
val TintVignette = MirageShader.imageFilter(
  name = "tint-vignette",
  uniformsFactory = ::TintVignetteUniforms,
  agsl = TINT_VIGNETTE,
)

private const val TINT_VIGNETTE = """
half4 main(float2 xy) {
    half4 src = content.eval(xy);
    // Mix a flat tint into the content, premultiplied like the content
    half3 tinted = mix(src.rgb, tint.rgb * src.a, half(amount));
    // Darken toward the edges
    float2 uv = xy / mirageResolution;
    float d = distance(uv, float2(0.5));
    float v = 1.0 - vignette * smoothstep(0.3, 0.75, d);
    return half4(tinted * half(v), src.a);
}
"""
```

```kotlin
Modifier.mirage {
  filter(TintVignette) {
    tint(Color(0xFF7E57C2))
    amount(0.5f)
  }
}
```

- The compiler declares the uniforms and the built-in values for you.
- A `colorFilter` defines `half4 kernel(float2 p, half4 src)` instead of `main`, and reads the content only through `src`. An overlay must not name `content`.
- `MirageShader.raw` takes your source without any change, so declare the uniforms in it.
- Derivative functions (`fwidth`, `dFdx`, `dFdy`), preprocessor directives (`#`) and `sk_FragCoord` are rejected, because no runtime shader has them.

To repeat the color of the edge [outside the content](https://skydoves.github.io/Cloudy/shaders/first-shader.md#outside-the-content):

```glsl
half4 color = content.eval(clamp(p, float2(0.5), mirageResolution - 0.5));
```

## Errors

A mistake that the library finds throws a `MirageShaderException`, which is an `IllegalArgumentException`. Its `code` tells what is wrong, and its `hint` tells how to fix it.

| Mistake | When it throws |
| --- | --- |
| In a Kotlin body | Where you create the shader. Only a `shaderFunction` outside of a body throws where you declare it, for a name that the shader language reserves or cannot read |
| A forbidden word in source text, or `content` where there is none | When the shader is compiled for drawing |
| A syntax error in source text | When the platform compiles it, with the platform's own exception. Android 12L and older skip the shader instead |

A Kotlin body also throws for:

- `==` between two different shader values or int uniforms, or the `value` of a uniform
- a number that is NaN or infinite, or a division by the number 0, in the body of a shader with a `ShaderUniforms` class. The body of a lambda calculates with the numbers of the moment, such as a width before the first layout, so it does not throw. The pixels that use such a number are not defined
- a uniform of another `ShaderUniforms` object, or one that the body of another shader declared
- a uniform or a `shaderFunction` whose name is taken, such as `sign` or `distance`, or has other characters than A to Z, digits and `_`
- an index outside of an array uniform
- a `loop` whose `maxIterations` is not from 1 to 99,999. A `count` outside that range is fine: it is known only when the shader runs, and `maxIterations` limits it
- a `guard` in a shader function that does not return a `Half4`

Other mistakes compile and draw a wrong picture, such as a color that is not multiplied by its alpha, a position from 0 to 1 where pixels are expected, or a large number in a `half`, which has only about three digits on many phones, although it can look right on a desktop. A few, such as blocks nested more than about 14 levels deep, fail when the shader is drawn. A `When` inside the second or a later case of another `When` gets there sooner, after 3 to 7 levels.
