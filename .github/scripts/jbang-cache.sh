#!/usr/bin/env bash
# ---------------------------------------------------------------------------
# Copyright the original author or authors.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#    http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
# ---------------------------------------------------------------------------

# Makes sure the JBang cache folder holds everything the CLI tests need, so the
# tests do not depend on Maven Central (which rate-limits CI with HTTP 429).
#
# Usage: jbang-cache.sh camel|citrus
#
# A cache that works offline and was built in the current epoch is left alone.
# Otherwise it is rebuilt from scratch, which picks up the `latest` CLI release
# and drops the artifacts of older ones. When the rebuild fails, an older cache
# that still works is put back.
#
# Environment:
#   JBANG_CACHE_ROOT        cache folder; JBANG_REPO, JBANG_CACHE_DIR and the
#                           maven.repo.local of JBANG_APP_JAVA_OPTIONS are in it
#   JBANG_CACHE_EPOCH       the cache is rebuilt when this value changes
#   JBANG_CACHE_RETRY_DELAY seconds before the 2nd attempt, doubled for the 3rd
#
# Writes `rebuilt=true` to GITHUB_OUTPUT when there is a new cache to save.

set -euo pipefail

app=${1:?Usage: jbang-cache.sh camel|citrus}
root=${JBANG_CACHE_ROOT:?}
epoch=${JBANG_CACHE_EPOCH:?}
retry_delay=${JBANG_CACHE_RETRY_DELAY:-30}
previous="${root}.previous"

project=$(cd "$(dirname "$0")/../.." && pwd)
camel_routes="$project/endpoints/citrus-camel/src/test/resources/org/citrusframework/camel/integration"
citrus_tests="$project/connectors/citrus-jbang-connector/src/test/resources/org/citrusframework/jbang/sample"

# Both CLIs leave a work folder in the current directory.
cd "$(mktemp -d)"

# Runs what the tests run. `--version` is not enough: `camel run` downloads the
# components of a route itself, after JBang has resolved the CLI.
run_app() {
  case "$app" in
    camel)
      jbang "$@" -Dgreeting=Citrus camel@apache/camel run --max-seconds=3 --stub=kafka \
        "$camel_routes/route.yaml" "$camel_routes/echo-events.yaml"
      ;;
    citrus)
      jbang "$@" citrus@citrusframework/citrus run "$citrus_tests/hello.citrus.it.yaml"
      ;;
    *)
      echo "Unknown app: $app" >&2
      return 2
      ;;
  esac
}

# --offline only stops JBang itself. The hosts file stops the launched app: the
# JVM then resolves the names listed there and no others.
works_offline() {
  run_app --offline -Djdk.net.hosts.file=/etc/hosts
}

rm -rf "$previous"
if [ -d "$root" ]; then
  if works_offline; then
    if [ "$(cat "$root/epoch" 2>/dev/null || true)" = "$epoch" ]; then
      echo "JBang cache is complete and up to date."
      exit 0
    fi
    mv "$root" "$previous"
  else
    rm -rf "$root"
  fi
fi

for attempt in 1 2 3; do
  if run_app && works_offline; then
    echo "$epoch" > "$root/epoch"
    rm -rf "$previous"
    echo "rebuilt=true" >> "${GITHUB_OUTPUT:-/dev/null}"
    echo "JBang cache has been rebuilt."
    exit 0
  fi
  echo "Attempt $attempt to rebuild the JBang cache failed."
  if [ "$attempt" -lt 3 ]; then
    sleep $((attempt * retry_delay))
  fi
done

if [ -d "$previous" ]; then
  rm -rf "$root"
  mv "$previous" "$root"
  echo "::warning::Could not rebuild the JBang cache, using the previous one."
  exit 0
fi

echo "::error::Could not build the JBang cache."
exit 1
