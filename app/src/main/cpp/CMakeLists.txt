cmake_minimum_required(VERSION 3.22)
project(ltmt)

set(PREBUILT_DIR "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/${ANDROID_ABI}")
set(CT2_INCLUDE "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/include")

add_library(ctranslate2 SHARED IMPORTED)
set_target_properties(ctranslate2 PROPERTIES
    IMPORTED_LOCATION "${PREBUILT_DIR}/libctranslate2.so")

add_library(sentencepiece STATIC IMPORTED)
set_target_properties(sentencepiece PROPERTIES
    IMPORTED_LOCATION "${PREBUILT_DIR}/libsentencepiece.a")

add_library(sentencepiece_deps STATIC IMPORTED)
set_target_properties(sentencepiece_deps PROPERTIES
    IMPORTED_LOCATION "${PREBUILT_DIR}/libsentencepiece_deps.a")

add_library(ltmt SHARED ltmt.cpp)
target_include_directories(ltmt PRIVATE
    "${CT2_INCLUDE}"
    "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/include"
    "${CMAKE_CURRENT_SOURCE_DIR}/prebuilt/include/ctranslate2")
target_link_libraries(ltmt
    ctranslate2
    sentencepiece
    sentencepiece_deps
    log)
