#!/bin/sh
# Requires Inkscape and DejaVu Sans/Serif. Run from any working directory.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
for locale in tr-TR en-US; do
    dir="$root/fastlane/metadata/android/$locale/images"
    mkdir -p "$dir"
    case "$locale" in
        tr-TR) subtitle='Roman ve öykü editörü' ;;
        en-US) subtitle='Write novels and stories' ;;
    esac
    sed "s|Roman ve öykü editörü|$subtitle|" "$root/art/feature-graphic.svg" |
        inkscape --pipe --export-width=1024 --export-height=500 \
            --export-png-color-mode=RGB_8 --export-filename="$dir/featureGraphic.png"
done
