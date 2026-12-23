cmake_minimum_required(VERSION 3.22.1)
project(suplawear C CXX)
set(CMAKE_CXX_STANDARD 17)
add_library(suplawear SHARED jni.cpp wear_core.cpp channels.cpp supla_proto.cpp
  supla_common/srpc.c supla_common/proto.c supla_common/lck.c supla_common/log.c)
# Biblioteka SUPLA w tym samym, sprawdzonym wariancie co w Supla Watch (bez watkow i dziennika)
target_include_directories(suplawear PRIVATE . compat)
target_compile_definitions(suplawear PRIVATE ARDUINO ARDUINO_ARCH_ESP32 ESP32)
target_link_options(suplawear PRIVATE -Wl,-z,max-page-size=16384)
