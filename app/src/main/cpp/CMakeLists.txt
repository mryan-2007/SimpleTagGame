cmake_minimum_required(VERSION 3.22.1)
project(SimpleTag LANGUAGES CXX)

add_library(simpletag SHARED self_check.cpp)
target_compile_features(simpletag PRIVATE cxx_std_17)
target_compile_options(simpletag PRIVATE -Wall -Wextra -Werror)

# OpenCV Android 4.11.0 (Apache-2.0). Import only native binaries and
# headers, so the NDK supplies the sole shared C++ runtime.
function(import_opencv)
    set(cache "${CMAKE_CURRENT_SOURCE_DIR}/../../../.cxx/opencv-4.11.0")
    file(MAKE_DIRECTORY "${cache}")
    file(LOCK "${cache}/download.lock" GUARD FUNCTION)
    set(aar "${cache}/opencv.aar")
    file(DOWNLOAD "https://repo.maven.apache.org/maven2/org/opencv/opencv/4.11.0/opencv-4.11.0.aar"
        "${aar}" TLS_VERIFY ON
        EXPECTED_HASH SHA256=c21ae9c7bb88795e7abefac74b83c458022298248b4ee72fbf62df7f085dbda7)
    set(headers "prefab/modules/opencv_java4/include")
    set(lib "jni/${ANDROID_ABI}/libopencv_java4.so")
    file(ARCHIVE_EXTRACT INPUT "${aar}" DESTINATION "${cache}" PATTERNS "${headers}/*" "${lib}")
    add_library(opencv_java4 SHARED IMPORTED)
    set_target_properties(opencv_java4 PROPERTIES IMPORTED_LOCATION "${cache}/${lib}"
        INTERFACE_INCLUDE_DIRECTORIES "${cache}/${headers}")
endfunction()
import_opencv()
target_sources(simpletag PRIVATE vision.cpp)
target_link_libraries(simpletag PRIVATE opencv_java4)
