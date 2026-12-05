cmake_minimum_required(VERSION 3.20)
project(tacz_native LANGUAGES C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

add_library(tacz_crypto STATIC
    crypto/xform.c
    crypto/sha256.c
    crypto/kdf.c
    crypto/aes_gcm.c
    crypto/payload.c
)
target_include_directories(tacz_crypto PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
target_link_libraries(tacz_crypto PUBLIC bcrypt)

add_executable(test_crypto tests/test_crypto.c)
target_link_libraries(test_crypto PRIVATE tacz_crypto)

add_library(tacz_payload SHARED payload/core.c)
target_include_directories(tacz_payload PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
set_target_properties(tacz_payload PROPERTIES PREFIX "" OUTPUT_NAME "tacz_payload")
target_compile_options(tacz_payload PRIVATE /MT)
target_compile_definitions(tacz_payload PRIVATE TACZ_BUILDING_PAYLOAD)

add_executable(pack_payload tools/pack_payload.c)
target_link_libraries(pack_payload PRIVATE tacz_crypto)
target_include_directories(pack_payload PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

set(TGEN_H ${CMAKE_CURRENT_BINARY_DIR}/driver_payload_data.h)
add_custom_command(OUTPUT ${TGEN_H}
    COMMAND pack_payload "$<TARGET_FILE:tacz_payload>" ${TGEN_H}
    DEPENDS tacz_payload pack_payload
    WORKING_DIRECTORY ${CMAKE_CURRENT_BINARY_DIR}
    COMMENT "packing payload")
add_custom_target(gen_payload DEPENDS ${TGEN_H})

add_library(tacz_driver SHARED
    driver/driver.c
    driver/pe_mapper.c
    crypto/xform.c
    crypto/sha256.c
    crypto/kdf.c
    crypto/aes_gcm.c
    crypto/payload.c
)
target_include_directories(tacz_driver PRIVATE ${CMAKE_CURRENT_SOURCE_DIR} ${CMAKE_CURRENT_BINARY_DIR})
target_link_libraries(tacz_driver PRIVATE bcrypt)
add_dependencies(tacz_driver gen_payload)
set_target_properties(tacz_driver PROPERTIES PREFIX "" OUTPUT_NAME "tacz_driver")

add_executable(test_driver tests/test_driver.c)
target_link_libraries(test_driver PRIVATE bcrypt)

add_library(tacz_payload_core STATIC payload/core.c)
target_include_directories(tacz_payload_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})

add_executable(test_core tests/test_core.c)
target_link_libraries(test_core PRIVATE tacz_payload_core)
