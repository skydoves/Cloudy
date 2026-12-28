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
package docs.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import docs.theme.DocsTheme

private const val RELEASED_README_URL =
  "https://github.com/skydoves/Cloudy/blob/1.0.0-alpha01/README.md"

/** Remove this file and its calls when the version after 1.0.0-alpha01 is released. */
@Composable
fun VersionNotice(modifier: Modifier = Modifier) {
  val linkStyles = TextLinkStyles(
    style = SpanStyle(
      color = DocsTheme.colors.primary,
      textDecoration = TextDecoration.Underline,
    ),
  )

  Callout(
    text = buildAnnotatedString {
      withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
        append("Not released yet: ")
      }
      append(
        "the examples on this site are for the next version. In 1.0.0-alpha01, radius is an " +
          "Int in pixels, such as Modifier.cloudy(radius = 15), and some other names are " +
          "different. For that version, read the ",
      )
      withLink(LinkAnnotation.Url(RELEASED_README_URL, linkStyles)) {
        append("1.0.0-alpha01 README")
      }
      append(
        ", but in its Mirage examples write MirageShaders for MirageOptics and MirageShader " +
          "for Optic.",
      )
    },
    modifier = modifier,
    type = CalloutType.WARNING,
  )
}
