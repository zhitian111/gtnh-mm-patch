#!/usr/bin/env bash
# Read-only. Does not start Minecraft, contact the server or write into the instance.
set -euo pipefail
P=${PRISM_HOME:-"$HOME/.local/share/PrismLauncher"}
I=${GTNH_INSTANCE:-"$P/instances/GT_New_Horizons_2.8.4_Java_17-25"}
M="$I/.minecraft"
J=${MM_ORIGINAL:-$M/mods/matter-manipulator-0.0.51-GTNH.jar}
B=${MM_JDK:-"$P/java/java-runtime-epsilon"}/bin
expected=baaa14b418818dba8469421beca370011233096a577a9507431c830e73217946
printf 'Instance: %s\nTarget: %s\n' "$I" "$J"
[[ -f "$J" ]] || { echo 'Expected MM jar is missing.' >&2; exit 1; }
printf '%s  %s\n' "$expected" "$J" | sha256sum --check -
[[ -x "$B/javap" ]] || { echo 'Point MM_JDK at a JDK containing bin/javap.' >&2; exit 1; }
if (( $# )); then
  exec "$B/javap" -classpath "$J" -p -s -c "$@"
fi
grep -E '^(JavaPath|JavaVersion|MaxMemAlloc|MinMemAlloc)=' "$I/instance.cfg"
printf 'Development javap: '
"$B/javap" -version
unzip -tq "$J"
unzip -p "$J" META-INF/MANIFEST.MF
sha256sum "$M/config/matter-manipulator.cfg"
printf '\nClient dependencies (do not copy them over the server jars):\n'
sha256sum "$M"/mods/{appliedenergistics2-rv3-beta-695-GTNH,ae2fc-1.4.120-gtnh,gregtech-5.09.51.482}.jar
printf '\nTo inspect a class pass its fully qualified name, e.g.\n'
printf '%s\n' 'bash inspect-mm.sh com.recursive_pineapple.matter_manipulator.common.items.manipulator.MMKeyInputs'
