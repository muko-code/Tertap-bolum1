#!/bin/sh
# The checked-in xxxhdpi TK artwork is the master for all three variants.
# An optional output directory allows regeneration without editing the checkout.
set -eu
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
src="$root/app/src/main/res/mipmap-xxxhdpi"
out=${1:-"$root/app/src/main/res"}
for density in mdpi hdpi xhdpi xxhdpi xxxhdpi; do
    case "$density" in
        mdpi) size=48 ;;
        hdpi) size=72 ;;
        xhdpi) size=96 ;;
        xxhdpi) size=144 ;;
        xxxhdpi) size=192 ;;
    esac
    dir="$out/mipmap-$density"
    mkdir -p "$dir"
    for name in ic_launcher ic_launcher_round ic_launcher_foreground; do
        px=$size
        if [ "$name" = ic_launcher_foreground ]; then px=$((size * 9 / 4)); fi
        if [ "$density" = xxxhdpi ]; then
            if ! [ "$dir" -ef "$src" ]; then cp "$src/$name.png" "$dir/"; fi
        else
            magick "$src/$name.png" -resize "${px}x${px}" -strip "PNG32:$dir/$name.png"
        fi
    done
done
