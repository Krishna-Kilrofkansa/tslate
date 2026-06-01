cmake_minimum_required(VERSION 3.10)

project(whisper.cpp)

set(CMAKE_CXX_STANDARD 17)
set(WHISPER_LIB_DIR ${CMAKE_SOURCE_DIR})

set(
    SOURCE_FILES
    ${WHISPER_LIB_DIR}/src/whisper.cpp
    ${CMAKE_SOURCE_DIR}/jni.c
)

find_library(LOG_LIB log)

include(FetchContent)

function(build_library target_name)
    add_library(
        ${target_name}
        SHARED
        ${SOURCE_FILES}
    )

    target_compile_definitions(${target_name} PUBLIC GGML_USE_CPU WHISPER_VERSION="1.5.0")

    if (${target_name} STREQUAL "whisper_v8fp16_va")
        target_compile_options(${target_name} PRIVATE -march=armv8.2-a+fp16)
        set(GGML_COMPILE_OPTIONS                      -march=armv8.2-a+fp16)
    elseif (${target_name} STREQUAL "whisper_vfpv4")
        target_compile_options(${target_name} PRIVATE -mfpu=neon-vfpv4)
        set(GGML_COMPILE_OPTIONS                      -mfpu=neon-vfpv4)
    endif ()

    if (NOT ${CMAKE_BUILD_TYPE} STREQUAL "Debug")
        target_compile_options(${target_name} PRIVATE -O3)
        target_compile_options(${target_name} PRIVATE -fvisibility=hidden -fvisibility-inlines-hidden)
        target_compile_options(${target_name} PRIVATE -ffunction-sections -fdata-sections)

        target_link_options(${target_name} PRIVATE -Wl,--gc-sections)
        target_link_options(${target_name} PRIVATE -Wl,--exclude-libs,ALL)
        target_link_options(${target_name} PRIVATE -flto)
    endif ()

    FetchContent_Declare(ggml SOURCE_DIR ${WHISPER_LIB_DIR}/ggml)
    FetchContent_MakeAvailable(ggml)
    target_compile_options(ggml PRIVATE ${GGML_COMPILE_OPTIONS})
    target_link_libraries(${target_name} ${LOG_LIB} android ggml)

endfunction()

if (${ANDROID_ABI} STREQUAL "arm64-v8a")
    build_library("whisper_v8fp16_va")
elseif (${ANDROID_ABI} STREQUAL "armeabi-v7a")
    build_library("whisper_vfpv4")
endif ()

build_library("whisper") # Default target

include_directories(${WHISPER_LIB_DIR}/include)
include_directories(${WHISPER_LIB_DIR}/ggml/include)
include_directories(${WHISPER_LIB_DIR}/ggml/src/ggml-cpu)

# --- CTranslate2 Integration ---

# Add CTranslate2 JNI wrapper
add_library(ctranslate2_jni SHARED ${CMAKE_SOURCE_DIR}/ctranslate2_jni.cpp)

# Import the prebuilt CTranslate2 library
add_library(ctranslate2 SHARED IMPORTED)
set_target_properties(ctranslate2 PROPERTIES IMPORTED_LOCATION ${CMAKE_SOURCE_DIR}/../jniLibs/${ANDROID_ABI}/libctranslate2.so)

# Include headers from the user's project and SentencePiece
target_include_directories(ctranslate2_jni PRIVATE "C:/projects/CTranslate2/include")
target_include_directories(ctranslate2_jni PRIVATE "${CMAKE_SOURCE_DIR}/sentencepiece/src")

# Link the JNI wrapper against the prebuilt CTranslate2, log, and android libs
target_link_libraries(ctranslate2_jni ctranslate2 ${LOG_LIB} android)

# --- SentencePiece Integration ---
set(SPM_ENABLE_SHARED OFF CACHE BOOL "Disable SPM shared lib")
set(SPM_ENABLE_TCMALLOC OFF CACHE BOOL "Disable tcmalloc")
set(SPM_BUILD_TEST OFF CACHE BOOL "Disable SPM tests")
set(SPM_BUILD_BIN OFF CACHE BOOL "Disable SPM binaries")

add_subdirectory(${CMAKE_SOURCE_DIR}/sentencepiece)

# Ensure SentencePiece binaries/libs can link to the Android log library if needed
if(POLICY CMP0079)
  cmake_policy(SET CMP0079 NEW)
endif()
target_link_libraries(sentencepiece-static PUBLIC ${LOG_LIB})

target_link_libraries(ctranslate2_jni sentencepiece-static)
