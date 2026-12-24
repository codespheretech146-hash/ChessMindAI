cmake_minimum_required(VERSION 3.22.1)
project(stockfish_jni LANGUAGES CXX)

# Optional NDK source-build integration for official Stockfish C++ sources.
# Enable with: gradle assembleDebug -PenableStockfishJni=true
# Expects official Stockfish sources cloned under:
#   core/engine/src/main/cpp/stockfish/src/

set(STOCKFISH_SRC_DIR "${CMAKE_CURRENT_SOURCE_DIR}/stockfish/src")

if(EXISTS "${STOCKFISH_SRC_DIR}/main.cpp")
    file(GLOB_RECURSE SF_SOURCES
        "${STOCKFISH_SRC_DIR}/*.cpp"
    )
    list(FILTER SF_SOURCES EXCLUDE REGEX ".*/main\\.cpp$")

    add_library(stockfish_jni SHARED
        stockfish_jni.cpp
        ${SF_SOURCES}
    )
    target_include_directories(stockfish_jni PRIVATE "${STOCKFISH_SRC_DIR}")
    target_compile_options(stockfish_jni PRIVATE -O3 -fno-exceptions -fno-rtti -DNDEBUG)
    target_link_options(stockfish_jni PRIVATE "-Wl,-z,max-page-size=16384")
    target_link_libraries(stockfish_jni log android)
else()
    message(WARNING "Stockfish source not found at ${STOCKFISH_SRC_DIR}. Using standalone libstockfish.so binary via ProcessBuilder.")
endif()
