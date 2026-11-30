#!/usr/bin/env sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
VERSION="${1:-}"
case "$VERSION" in
  1.21.11) ;;
  *) echo "Usage: $0 {1.21.11}" >&2; echo "Only the listed profiles are configured; other versions require porting and testing." >&2; exit 2 ;;
esac
if ! command -v gradle >/dev/null 2>&1; then
  echo "Gradle is not installed. Install Java 21 and Gradle, then rerun this script." >&2
  exit 127
fi
cd "$ROOT"
gradle --no-daemon clean build -PmcVersion="$VERSION"
echo "If successful, the version-specific JAR is in build/libs/. Test it in a disposable world before using it on a real world."
