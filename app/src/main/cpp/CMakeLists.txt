cmake_minimum_required(VERSION 3.22.1)
project("nianbai_jni" LANGUAGES C CXX)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# 上游 qwentts.cpp 原样源码编译出的 libqwen.so（+ libggml*.so）由 scripts/build_native.sh
# 放进 app/src/main/jniLibs/<abi>/。存在就链接真引擎；不存在就编译 ABI 桩，
# 保证任何情况下 JNI 桥都能编译、App 装上去不崩、isAvailable() 如实返回 false。
set(ENGINE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}")
if(EXISTS "${ENGINE_DIR}/libqwen.so")
    add_library(qwen_engine SHARED IMPORTED)
    set_target_properties(qwen_engine PROPERTIES IMPORTED_LOCATION "${ENGINE_DIR}/libqwen.so")
    add_library(nianbai_jni SHARED nianbai_jni.cpp)
    target_compile_definitions(nianbai_jni PRIVATE NB_HAVE_QWEN=1)
    target_link_libraries(nianbai_jni qwen_engine android log)
else()
    add_library(nianbai_jni SHARED nianbai_jni_stub.cpp)
    target_compile_definitions(nianbai_jni PRIVATE NB_HAVE_QWEN=0)
    target_link_libraries(nianbai_jni android log)
endif()
target_include_directories(nianbai_jni PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/include")
