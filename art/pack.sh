#!/bin/sh
# Encodes the rendered plates into the sample app. Geometry stays lossless: chroma subsampling bends normals.
set -e
cd "$(dirname "$0")/out"
target=../../app/src/commonMain/composeResources/files/art
mkdir -p "$target"
for name in castle ice harbor reef treasure; do
  [ -f "$name.png" ] && magick "$name.png" -resize 1440x2160! -quality 86 -define webp:method=6 "$target/$name.webp"
  [ -f "${name}_geometry.png" ] && magick "${name}_geometry.png" -define webp:lossless=true "$target/${name}_geometry.webp"
done
magick frost.png -define webp:lossless=true "$target/frost.webp"
# The shelf shows the lost city with its sun, the scene adds the sun itself.
[ -f city_lit.png ] && magick city_lit.png -quality 86 -define webp:method=6 "$target/city.webp"
[ -f city.png ] && magick city.png -resize 1440x2160! -quality 86 -define webp:method=6 "$target/city_dusk.webp"
[ -f city_geometry.png ] && magick city_geometry.png -resize 720x1080! -define webp:lossless=true "$target/city_geometry.webp"
[ -f city_shadows.png ] && magick city_shadows.png -define webp:lossless=true "$target/city_shadows.webp"
for name in globe_base lantern; do magick "$name.png" -quality 90 "$target/$name.webp"; done
