#!/bin/sh
# Use the high-resolution TK foreground with the same proportions as the square icon.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
output=${1:-"$root/fastlane/metadata/android/en-US/images/icon.png"}
mkdir -p "$(dirname -- "$output")"
magick "$root/app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png" \
    -trim +repage -resize 368x368 -background black -gravity center \
    -extent 512x512 -alpha remove -strip "PNG32:$output"

if [ "$#" -eq 0 ]; then
    cp "$output" "$root/fastlane/metadata/android/tr-TR/images/icon.png"
fi
