cmake_minimum_required(VERSION 3.16)

if(WIN32)
    enable_language(RC)
    add_library(ravex_calculator SHARED
        main/calculator.cpp
        main/calculator_jni_windows.cpp
        res/calculator.rc
    )
else()
    add_library(ravex_calculator SHARED
        main/calculator.cpp
        main/calculator_jni.cpp
    )
endif()

target_include_directories(ravex_calculator PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
    ${JNI_INCLUDE_DIRS}
)

if(WIN32)
    target_link_libraries(ravex_calculator PRIVATE ${JNI_LIBRARIES} comctl32 msimg32 dwmapi)
else()
    find_package(PkgConfig REQUIRED)
    pkg_check_modules(GTK3 REQUIRED gtk+-3.0)
    target_include_directories(ravex_calculator PRIVATE ${GTK3_INCLUDE_DIRS})
    target_link_libraries(ravex_calculator PRIVATE
        ${JNI_LIBRARIES}
        ${GTK3_LIBRARIES}
        pthread
    )
endif()

set_target_properties(ravex_calculator PROPERTIES
    OUTPUT_NAME "ravex_calculator"
    LIBRARY_OUTPUT_DIRECTORY "${CMAKE_SOURCE_DIR}/../../../src/main/resources/assets/ravex/natives"
    RUNTIME_OUTPUT_DIRECTORY "${CMAKE_SOURCE_DIR}/../../../src/main/resources/assets/ravex/natives"
)

if(MINGW)
    target_link_options(ravex_calculator PRIVATE -static-libgcc -static-libstdc++ -static)
endif()

if(WIN32)
    set_target_properties(ravex_calculator PROPERTIES PREFIX "")
else()
    set_target_properties(ravex_calculator PROPERTIES PREFIX "lib")
endif()

if(WIN32)
    set_target_properties(ravex_calculator PROPERTIES SUFFIX ".dll")
elseif(UNIX AND NOT APPLE)
    set_target_properties(ravex_calculator PROPERTIES SUFFIX ".so")
endif()
