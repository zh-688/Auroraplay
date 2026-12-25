cmake_minimum_required(VERSION 3.22.1)
project(mobile_guard)

string(REPLACE "," ";" KOREPLAY_OLLVM_ABI_LIST "${KOREPLAY_OLLVM_ABIS}")
if(KOREPLAY_OLLVM_ABI_LIST AND ANDROID_ABI IN_LIST KOREPLAY_OLLVM_ABI_LIST)
    # 这些 ABI 的 guard 由混淆工具链单独编译，其余 ABI 仍在这里编
    message(STATUS "mobile_guard for ${ANDROID_ABI} 交给混淆工具链：${KOREPLAY_OLLVM_ABI_LIST}")
else()
    add_library(mobile_guard SHARED mobile_guard.cpp guard_cipher.cpp)
    target_compile_options(mobile_guard PRIVATE -fvisibility=hidden -fvisibility-inlines-hidden -O2
        -ffile-prefix-map==. -ffile-prefix-map==.)
    # 稳定的 build id 让同一份源码重编出同样的字节：guard 哈希变，已装插件就会失效
    target_link_options(mobile_guard PRIVATE -Wl,--build-id=none)
    target_include_directories(mobile_guard PRIVATE "${MOBILE_GUARD_MATERIAL_DIR}")
endif()
