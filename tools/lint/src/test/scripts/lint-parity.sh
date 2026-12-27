#!/usr/bin/env bash
# Run after installing the Citrus plugin, lint and JBang, and caching
# ./mvnw -pl tools/jbang dependency:build-classpath -DincludeScope=runtime
set -euo pipefail
cd "$(dirname "$0")/../../../../.."
root=$PWD
fixtures=$root/tools/lint/src/test/resources/parity
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

./mvnw -o -q -pl tools/jbang dependency:build-classpath -DincludeScope=runtime -Dmdep.outputFile="$tmp/deps"
deps=$(cat "$tmp/deps")
lint=$(tr ':' '\n' < "$tmp/deps" | grep '/citrus-lint-[^/]*\.jar$')
version=$(basename "$(dirname "$lint")")
cli=$root/tools/jbang/target/citrus-jbang-$version.jar
catalog=catalog/citrus/$version/citrus-catalog-aggregate-functions.json
jar tf "$cli" > "$tmp/entries"
grep -Fxq "citrus-$catalog" "$tmp/entries"
cp "$lint" "$tmp/broken.jar"
zip -qd "$tmp/broken.jar" "META-INF/citrus-lint/$catalog"

# Apply the same parent properties as the Invoker project.
property() {
    sed -n "s|.*<$1>\\(.*\\)</$1>.*|\\1|p" pom.xml
}
sed -e "s/@project.version@/$version/" \
    -e "s/@maven.resource.plugin.version@/$(property maven.resource.plugin.version)/" \
    -e "s/@maven.compiler.version@/$(property maven.compiler.version)/" \
    tools/maven/citrus-maven-plugin-integration/src/it/lint-invalid/pom.xml > "$tmp/pom.xml"

cd "$tmp"
resources=src/test/resources
mkdir -p "$resources"
maven=("$root/mvnw" -o -f pom.xml -Dstyle.color=never)
run() {
    local expected_status=$1 status=0
    shift
    "$@" > log 2>&1 || status=$?
    if [[ $status != "$expected_status" ]]; then
        cat log >&2
        echo "Expected $expected_status from $1, got $status" >&2
        exit 1
    fi
    if [[ $1 == "${maven[0]}" ]]; then
        sed -E 's/^\[(INFO|WARN|ERROR)\] //' log
    else
        cat log
    fi | tr -d '\r' |
        sed -n '/^Analyzing /,/^[0-9][0-9]* errors, [0-9][0-9]* warnings/p' > report
    if [[ ! -s report ]]; then
        cat log >&2
        exit 1
    fi
}

compare() {
    local status=$1 expected=$2
    run "$status" java -cp "$cli:$deps" main.CitrusJBang lint "$resources"
    diff -u "$expected" report
    for goal in test-compile citrus:lint; do
        run "$status" "${maven[@]}" "$goal"
        diff -u "$expected" report
    done
}

cp "$fixtures/OrderTest.citrus.yaml" "$fixtures/PaymentTest.xml" "$resources/"
compare 1 "$fixtures/expected.txt"
rm "$resources/OrderTest.citrus.yaml" "$resources/PaymentTest.xml"
cp "$fixtures"/valid.citrus.* "$resources/"
cat > clean.txt <<'CLEAN'
Analyzing 1 YAML and 1 XML test files
Validating Citrus DSL semantics
Analyzed 2 files
0 errors, 0 warnings
CLEAN
compare 0 clean.txt

broken_deps="${deps%%"$lint"*}$tmp/broken.jar${deps#*"$lint"}"
run 2 java -cp "$cli:$broken_deps" main.CitrusJBang lint "$resources"
diff -u - report <<'INCOMPLETE'
Analyzing 0 YAML and 0 XML test files
Validating Citrus DSL semantics
.:[1,1] error [lint-catalog] Cannot load bundled Citrus lint catalog
Analyzed 0 files
0 errors, 0 warnings (incomplete)
INCOMPLETE
echo 'Packaged lint parity passed'
