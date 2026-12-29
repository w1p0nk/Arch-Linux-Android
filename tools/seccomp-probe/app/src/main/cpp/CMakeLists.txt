cmake_minimum_required(VERSION 3.22.1)
project(seccomp_probe C)

add_library(seccomp_probe SHARED seccomp_probe.c)
target_compile_features(seccomp_probe PRIVATE c_std_11)
target_compile_options(seccomp_probe PRIVATE -Wall -Wextra)
