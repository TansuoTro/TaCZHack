#include "kdf.h"
#include "sha256.h"

#include <string.h>

static void mix32(uint8_t x[32])
{
    for (int r = 0; r < 4; r++) {
        for (int i = 0; i < 32; i++) {
            x[i] ^= (uint8_t)(x[(i + 1) % 32] + (uint8_t)(r * 0x9e));
            x[i] = (uint8_t)((x[i] << 3) | (x[i] >> 5));
        }
    }
}

void tacz_kdf_derive(const uint8_t* seed, size_t seedLen,
                     const uint8_t salt[16],
                     uint32_t iterations,
                     uint8_t outKey[32],
                     uint8_t outXkey[32])
{
    uint8_t block[20];
    memcpy(block, salt, 16);
    block[16] = 0; block[17] = 0; block[18] = 0; block[19] = 1;

    uint8_t u[32], dk[32];
    tacz_hmac_sha256(seed, seedLen, block, 20, u);
    memcpy(dk, u, 32);

    for (uint32_t i = 1; i < iterations; i++) {
        tacz_hmac_sha256(seed, seedLen, u, 32, u);
        for (int j = 0; j < 32; j++) {
            dk[j] ^= u[j];
        }
    }

    mix32(dk);
    memcpy(outKey, dk, 32);

    uint8_t xin[40];
    memcpy(xin, dk, 32);
    memcpy(xin + 32, "TACZXFORM", 8);
    tacz_hmac_sha256(seed, seedLen, xin, 40, outXkey);
    mix32(outXkey);
}
