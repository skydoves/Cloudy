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
package demo.model

private val posterNames = listOf(
  "Frozen II",
  "Toy Story 4",
  "Zootopia",
  "Finding Dory",
  "Bambi",
  "Coco",
  "Alice in Wonderland",
  "The Lion King",
)

internal val githubPosterImageUrls = listOf(
  "https://user-images.githubusercontent.com/24237865/75087936-5c1d9f80-553e-11ea-81d3-a912634dd8f7.jpg",
  "https://user-images.githubusercontent.com/24237865/75087934-5a53dc00-553e-11ea-94f1-494c1c68a574.jpg",
  "https://user-images.githubusercontent.com/24237865/75087937-5c1d9f80-553e-11ea-8fc9-a7e520addde0.jpg",
  "https://user-images.githubusercontent.com/24237865/75088201-0ba84100-5542-11ea-8587-0c2823b05351.jpg",
  "https://user-images.githubusercontent.com/24237865/75087801-a56cef80-553c-11ea-9ae5-cf203c6ea8c2.jpg",
  "https://user-images.githubusercontent.com/24237865/75088277-dea85e00-5542-11ea-961b-7f0942cd8f47.jpg",
  "https://user-images.githubusercontent.com/24237865/75088202-0d720480-5542-11ea-85f3-8726e69a9a26.jpg",
  "https://user-images.githubusercontent.com/24237865/75087937-5c1d9f80-553e-11ea-8fc9-a7e520addde0.jpg",
)

/** One image URL per entry in [posterNames], in the same order. */
internal expect val posterImageUrls: List<String>

internal object MockUtil {
  fun getMockPosters(): List<Poster> = posterNames.zip(posterImageUrls, ::Poster)

  fun getMockPoster(): Poster = getMockPosters().random()
}
