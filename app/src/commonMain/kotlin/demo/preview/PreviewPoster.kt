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
package demo.preview

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import cloudydemo.app.generated.resources.Res
import cloudydemo.app.generated.resources.poster
import org.jetbrains.compose.resources.painterResource

/** Bundled stand-in for the network posters, so previews render offline. */
@Composable
internal fun PreviewPoster(modifier: Modifier) {
  Image(
    painter = painterResource(Res.drawable.poster),
    contentDescription = null,
    modifier = modifier,
    contentScale = ContentScale.Crop,
  )
}
