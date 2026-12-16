#!/usr/bin/env bash
# docs/icon.png, the launcher icon as a PNG for the README: Trackhop's icon (the beam and the
# turntable, icon tt-v-b: Trackhop's docs/assets/logo-icon.svg and res/drawable/ic_launcher_*.xml)
# with the Bridge's plug badge in the lower-left corner, level with the knob.
#
#   scripts/icon.sh              # writes docs/icon.png (512 px)
#   scripts/icon.sh preview DIR  # also 48/108 px previews and the themed (monochrome) layer
#   NO_BADGE=1 scripts/icon.sh   # without the badge: matches Trackhop's docs/store/icon512.png
#
# Needs ImageMagick 6 (`convert`; no SVG delegate). Drawn from the same geometry as the vector
# drawables (android/app/src/main/res/drawable/ic_launcher_*.xml): keep the two in step by hand.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
command -v convert >/dev/null || { echo "ImageMagick (convert) is required" >&2; exit 1; }
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT

# The background (ic_launcher_background.xml): a linear gradient on the 108-unit canvas from
# BEAM_FROM (offset 0) to BEAM_TO (offset 1) through BEAM_STOPS (offset and colour, in order).
BEAM_FROM="47.76,83.34"
BEAM_TO="60.24,24.66"
BEAM_STOPS="0 #000000 0.42 #000000 0.74 #400000 0.765 #421AFF 0.82 #59FFFF 1 #FFFFFF"

# beam OUT K: the background, 108·K px square.
beam() {
  local out=$1 k=$2 size lut=() s1 c1 prev_s="" prev_c="" ax ay bx by
  size=$((108*k))
  # The look-up strip: one segment per pair of stops, 1000 px for the whole gradient.
  set -- $BEAM_STOPS
  while [ $# -ge 2 ]; do
    s1=$1; c1=$2; shift 2
    [ -n "$prev_s" ] && lut+=( -size 1x$(awk "BEGIN{printf \"%d\", ($s1-($prev_s))*1000}") "gradient:$prev_c-$c1" )
    prev_s=$s1; prev_c=$c1
  done
  convert "${lut[@]}" -append "$tmp/lut.png"
  IFS=, read -r ax ay <<<"$BEAM_FROM"; IFS=, read -r bx by <<<"$BEAM_TO"
  convert -size "${size}x${size}" xc:black -sparse-color barycentric \
    "$(awk "BEGIN{print $ax*$k}"),$(awk "BEGIN{print $ay*$k}") black $(awk "BEGIN{print $bx*$k}"),$(awk "BEGIN{print $by*$k}") white" \
    "$tmp/lut.png" -clut "$out"
}

# The turntable (ic_launcher_foreground.xml), in the 256 units of logo-icon.svg, placed on the
# 108-unit canvas at 0.234375 from (24,24): the glass record and its grooves, the label, the sync
# arrow, the arm with its pivot and head, the pitch slider, the knob, the note and the spindle.
# __SPINDLE__ is the spindle's fill: dark on the icon, none on the themed layer
# (ic_launcher_monochrome.xml), where it is a ring.
TURNTABLE="
    push graphic-context
    translate 24,24 scale 0.234375,0.234375
    fill rgba(255,255,255,0.14) stroke rgba(255,255,255,0.55) stroke-width 2.5
    circle 112,136 112,56
    fill none stroke rgba(255,255,255,0.28) stroke-width 1.6
    circle 112,136 112,64
    circle 112,136 112,70
    circle 112,136 112,76
    circle 112,136 112,98
    stroke none fill rgba(255,255,255,0.20)
    circle 112,136 112,105
    fill none stroke white stroke-width 10 stroke-linecap round
    path 'M112,86 A50,50 0 1 1 63.94,122.22'
    stroke none fill white
    path 'M51.85,120.83 L68.62,105.88 L74.92,127.45 Z'
    fill rgba(255,255,255,0.18) stroke white stroke-width 4
    circle 204,44 204,27
    fill none stroke white stroke-width 12 stroke-linecap round stroke-linejoin round
    path 'M204,44 L204,113.6 L153,164.7'
    stroke none fill white
    circle 204,44 204,37
    push graphic-context
    translate 153,164.7 rotate -45 translate -153,-164.7
    roundrectangle 141,156.7 165,172.7 4,4
    pop graphic-context
    fill rgba(255,255,255,0.55)
    roundrectangle 219,120 225,178 3,3
    fill white
    roundrectangle 212,140 232,150 3,3
    fill rgba(255,255,255,0.18) stroke white stroke-width 3.5
    circle 220,214 220,201
    fill none stroke-linecap round
    line 220,214 225.8,207.1
    stroke none fill white
    push graphic-context
    translate 108,147 rotate -20 translate -108,-147
    ellipse 108,147 13.5,11 0,360
    pop graphic-context
    roundrectangle 116,114 122.4,147 3.2,3.2
    path 'M116,115 C127.2,117 136.2,126 132.2,140 C130.2,133 124.2,129 116,128 Z'
    fill __SPINDLE__ stroke white stroke-width 2
    circle 112,136 112,131.5
    pop graphic-context"

# Must match the badge path in ic_launcher_foreground.xml and ic_launcher_monochrome.xml: a disc
# (centre 38,75, r 5.94) with the plug cut out (even-odd), on the 108-unit canvas. On the icon (not
# the themed layer) a black ring, r 6.84, parts it from the record's rim it overlaps.
BADGE="M38,69.06 A5.94,5.94 0 1 1 38,80.94 A5.94,5.94 0 1 1 38,69.06 Z M36.29,71.22 h0.99 v2.34 h1.44 v-2.34 h0.99 v2.34 h0.9 v1.98 l-1.17,1.26 h-0.9 v2.16 h-1.08 v-2.16 h-0.9 l-1.17,-1.26 v-1.98 h0.9 Z"

# foreground OUT K SPINDLE RING: the turntable and the badge (unless NO_BADGE is set) on a
# transparent 108·K px canvas; RING=1 draws the badge's black ring (the icon, not the themed layer).
foreground() {
  local out=$1 k=$2 spindle=$3 ring=$4 size draw badge=""
  size=$((108*k))
  draw=${TURNTABLE/__SPINDLE__/$spindle}
  if [ -z "${NO_BADGE:-}" ]; then
    [ "$ring" = 1 ] && badge="stroke none fill black circle 38,75 44.84,75"
    badge="$badge stroke none fill white fill-rule evenodd path '$BADGE'"
  fi
  convert -size "${size}x${size}" xc:none -draw "scale $k,$k $draw $badge" "$out"
}

k=10
beam "$tmp/bg.png" $k
foreground "$tmp/fg.png" $k "#1A0B14" 1
convert "$tmp/bg.png" "$tmp/fg.png" -composite "$tmp/canvas.png"
# The launcher's visible square: the central 72 of 108 units, opaque.
visible() { convert "$tmp/canvas.png" -gravity center -crop 720x720+0+0 +repage -resize "${2}x${2}" -depth 8 -strip "$1"; }
visible "$root/docs/icon.png" 512
echo "icon: docs/icon.png"

if [ "${1:-}" = preview ]; then
  dir=${2:?preview needs a directory}; mkdir -p "$dir"
  for s in 48 108 512; do visible "$dir/icon_$s.png" "$s"; done
  # A circular mask, as most launchers show it.
  convert "$dir/icon_108.png" \( -size 108x108 xc:black -fill white -draw "circle 54,54 54,0" \) -alpha off -compose copy_opacity -composite "$dir/icon_round_108.png"
  # The themed icon: the monochrome layer's alpha in the launcher's colour on its tint.
  foreground "$tmp/mono.png" 2 none 0
  convert -size 216x216 xc:'#D8E2FF' \( "$tmp/mono.png" -fill '#2B4678' -colorize 100 \) -composite -gravity center -crop 144x144+0+0 +repage "$dir/icon_themed.png"
  echo "previews in $dir"
fi
