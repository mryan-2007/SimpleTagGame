cmake_minimum_required(VERSION 3.22.1)
project(SimpleTag LANGUAGES CXX)

add_library(simpletag SHARED self_check.cpp)
target_compile_features(simpletag PRIVATE cxx_std_17)
target_compile_options(simpletag PRIVATE -Wall -Wextra -Werror)
