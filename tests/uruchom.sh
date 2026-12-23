#!/bin/sh
# Test rdzenia na komputerze (Linux/macOS, gcc lub clang)
set -e
D=$(cd "$(dirname "$0")/.." && pwd); C=$D/app/src/main/cpp; B=$(mktemp -d)
F="-DARDUINO -DARDUINO_ARCH_ESP32 -DESP32 -I$C -I$C/compat -g -w -fsanitize=address"
for f in srpc proto lck log; do ${CC:-cc} -c $F "$C/supla_common/$f.c" -o "$B/$f.o"; done
${CXX:-c++} -std=c++17 $F "$D/tests/test_core.cpp" "$C/wear_core.cpp" "$C/supla_proto.cpp" "$C/channels.cpp" "$B"/*.o -o "$B/test"
[ -z "$1" ] || cp "$B/test" "$1"      # np. do uruchomienia jako serwer testowy
"$B/test"
