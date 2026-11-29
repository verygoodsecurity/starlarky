#!/usr/bin/env bash
set -ex

cd "$(dirname "$0")"

OS_TYPE=${OS_TYPE:-$(uname)}
OS_TYPE_LOWER=$(echo "$OS_TYPE" | tr '[:upper:]' '[:lower:]')
VERSION=${VERSION:-0.0.1}
# A pre-release such as v1.4.0-awg.5 gets no wheel: Python versions have no "-label" form. Its
# tests still run.
WHEEL=1
if [[ "$VERSION" =~ -[[:alnum:]] ]]; then
  WHEEL=0
fi

# You must run ./build-and-test-java.sh to build this
cp ./runlarky/target/larky-${OS_TYPE_LOWER} ./pylarky/larky-runner
chmod +x ./pylarky/larky-runner

# Run tests
if [ "$WHEEL" = 1 ]; then
  uv version "${VERSION}"
fi
uv sync --locked
uv run pytest pylarky/tests
if [ "$WHEEL" = 1 ]; then
  uv build --wheel
else
  echo "Pre-release ${VERSION}: not building a wheel"
fi