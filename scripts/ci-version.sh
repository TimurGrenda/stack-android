#!/usr/bin/env bash
# Prints the app's version name for a CI build. Versions follow Semantic Versioning 2.0.0
# (https://semver.org) strictly.
#
#   tag v1.2.3 or v1.2.3-beta.1  -> 1.2.3 / 1.2.3-beta.1 (fails if the tag isn't valid semver)
#   any other build              -> a pre-release of the next patch after the newest v* tag,
#                                   e.g. 1.2.4-dev.57+abc1234 (57 = run number, abc1234 = commit)
#
# Usage: ci-version.sh <git ref> <commit sha> <run number>
set -euo pipefail

ref="$1" sha="$2" run="$3"

# The official semver regex from semver.org, without the leading "v".
semver='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-((0|[1-9][0-9]*|[0-9]*[a-zA-Z-][0-9a-zA-Z-]*)(\.(0|[1-9][0-9]*|[0-9]*[a-zA-Z-][0-9a-zA-Z-]*))*))?(\+([0-9a-zA-Z-]+(\.[0-9a-zA-Z-]+)*))?$'

if [[ "$ref" == refs/tags/v* ]]; then
  version="${ref#refs/tags/v}"
  if ! [[ "$version" =~ $semver ]]; then
    echo "Tag v$version is not a semantic version. Use vMAJOR.MINOR.PATCH, e.g. v0.2.0 or v1.0.0-beta.1." >&2
    exit 1
  fi
  echo "$version"
  exit 0
fi

# Newest release tag reachable from this commit (needs the full history and tags).
last=$(git describe --tags --abbrev=0 --match 'v[0-9]*' 2>/dev/null || true)
last="${last#v}"
if [[ "$last" =~ $semver ]]; then
  major="${BASH_REMATCH[1]}" minor="${BASH_REMATCH[2]}" patch="${BASH_REMATCH[3]}"
  if [[ -n "${BASH_REMATCH[4]}" ]]; then
    next="$major.$minor.$patch"            # after 1.0.0-beta.1 comes 1.0.0
  else
    next="$major.$minor.$((patch + 1))"    # after 1.2.3 comes 1.2.4
  fi
else
  next="0.1.0"                             # no release yet
fi
echo "$next-dev.$run+${sha::7}"
