#!/usr/bin/env bash
# Use compiler artifacts already resolved by the Android build. JDK 17+.
set -euo pipefail
cd "$(dirname "$0")/../../../.."
cache="${GRADLE_USER_HOME:-$HOME/.gradle}/caches/modules-2/files-2.1"
classpath=""
for dep in org.jetbrains.kotlin/kotlin-compiler-embeddable/2.2.21 \
           org.jetbrains.kotlin/kotlin-stdlib/2.2.21 \
           org.jetbrains.kotlin/kotlin-reflect/2.1.0 \
           org.jetbrains.kotlinx/kotlinx-coroutines-core-jvm/1.9.0 \
           org.jetbrains/annotations/13.0; do
    name=${dep%/*}
    jar=("$cache/$dep"/*/"${name##*/}-${dep##*/}.jar")
    if [[ ! -f "${jar[0]}" && "$dep" == org.jetbrains.kotlin/kotlin-reflect/2.1.0 ]]; then
        jar=("$cache/org.jetbrains.kotlin/kotlin-reflect/2.0.20"/*/kotlin-reflect-2.0.20.jar)
    fi
    [[ -f "${jar[0]}" ]] || { echo "Missing $dep in Gradle cache" >&2; exit 1; }
    classpath="${classpath:+$classpath:}${jar[0]}"
done
exec java -Xmx1g -XX:ActiveProcessorCount=2 -cp "$classpath" scripts/lab/native-preview/cloud/ComponentMap.java
