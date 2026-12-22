cmake_minimum_required(VERSION 3.22.1)
project(honya-engine LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Two processor types are built at once, and without a limit they use up the computer's memory.
set_property(GLOBAL PROPERTY JOB_POOLS honya=5)
set(CMAKE_JOB_POOL_COMPILE honya)

set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
if(ANDROID_ABI STREQUAL "arm64-v8a")
    # The processor code is built in several versions, and the fastest one the phone supports is picked at run time.
    set(GGML_BACKEND_DL ON CACHE BOOL "" FORCE)
    set(GGML_CPU_ALL_VARIANTS ON CACHE BOOL "" FORCE)
else()
    # Emulators and computers: one version that every 64-bit processor runs.
    foreach(feature AVX AVX2 FMA F16C BMI2)
        set(GGML_${feature} OFF CACHE BOOL "" FORCE)
    endforeach()
endif()
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
foreach(part COMMON TESTS TOOLS EXAMPLES SERVER APP)
    set(LLAMA_BUILD_${part} OFF CACHE BOOL "" FORCE)
endforeach()
add_subdirectory(llama.cpp)

if(ANDROID)
    add_library(honya-engine SHARED engine.cpp jni.cpp)
    target_link_libraries(honya-engine PRIVATE llama ggml log)
else()
    # Lets the engine be tried on a computer: engine-check <model.gguf> <text file>
    add_executable(engine-check engine.cpp check.cpp)
    target_link_libraries(engine-check PRIVATE llama ggml)
endif()
