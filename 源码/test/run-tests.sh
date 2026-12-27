#!/usr/bin/env bash
# 前置：先执行 ../build.sh 生成 build/gen/R.java
set -euo pipefail
cd "$(dirname "$0")"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-/tmp/gradle-home}"
[ -f ../build/gen/af/shizuku/poc/R.java ] || (cd .. && ./build.sh >/dev/null)
gradle --no-daemon test "$@"
echo "截图输出：$(pwd)/build/shots"
