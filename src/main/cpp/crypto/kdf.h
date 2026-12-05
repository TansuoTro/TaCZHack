#ifndef TACZ_KDF_H
#define TACZ_KDF_H

#include <stddef.h>
#include <stdint.h>

#define TACZ_KDF_ITERATIONS 60000u

void tacz_kdf_derive(const uint8_t* seed, size_t seedLen,
                     const uint8_t salt[16],
                     uint32_t iterations,
                     uint8_t outKey[32],
                     uint8_t outXkey[32]);

#endif
