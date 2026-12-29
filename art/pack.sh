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
# Made by city_outline.py, blender -b -P blender/city.py -- 1, and city_lit.py, in that order.
# The shelf shows the lost city by night. The scene paints every hour itself over the plain one.
pack_city() { if [ -f "$1.png" ]; then magick "$1.png" -resize "$3" $4 "$target/$2.webp"; fi; }
pack_city city_night city 1440x2160! "-quality 86 -define webp:method=6"
pack_city city_day city_day 1440x2160! "-quality 86 -define webp:method=6"
pack_city city city_plain 1440x2160! "-quality 86 -define webp:method=6"
pack_city city_geometry city_geometry 720x1080! "-define webp:lossless=true"
pack_city city_shadows city_shadows 1120x352! "-define webp:lossless=true"
for name in globe_base lantern; do magick "$name.png" -quality 90 "$target/$name.webp"; done
