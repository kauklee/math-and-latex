cmake_minimum_required(VERSION 3.22)
project(mathdesign_seshat LANGUAGES CXX)

if(NOT BOOST_HEADERS_DIR)
    include(FetchContent)
    FetchContent_Declare(boost_headers
        URL https://archives.boost.io/release/1.74.0/source/boost_1_74_0.tar.bz2
        URL_HASH SHA256=83bfc1507731a0906e387fc28b7ef5417d591429e51e788417fe9ff025e116b1)
    FetchContent_GetProperties(boost_headers)
    if(NOT boost_headers_POPULATED)
        FetchContent_Populate(boost_headers)
    endif()
    set(BOOST_HEADERS_DIR "${boost_headers_SOURCE_DIR}")
endif()
if(NOT EXISTS "${BOOST_HEADERS_DIR}/boost/version.hpp")
    message(FATAL_ERROR "BOOST_HEADERS_DIR must contain boost/version.hpp")
endif()

file(GLOB SESHAT_SOURCES CONFIGURE_DEPENDS seshat/*.cc seshat/rnnlib4seshat/*.cpp)
add_library(mathdesign_seshat SHARED seshat_jni.cpp ${SESHAT_SOURCES})
target_include_directories(mathdesign_seshat PRIVATE
    seshat compat "${BOOST_HEADERS_DIR}")
set_target_properties(mathdesign_seshat PROPERTIES
    CXX_STANDARD 14 CXX_STANDARD_REQUIRED YES CXX_EXTENSIONS YES)
target_compile_options(mathdesign_seshat PRIVATE
    -include "${CMAKE_CURRENT_SOURCE_DIR}/compat/prelude.h"
    -Wno-deprecated-declarations -Wno-write-strings -Wno-unused-value
    -Wno-enum-constexpr-conversion)
