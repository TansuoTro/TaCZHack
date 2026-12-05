#ifndef TACZ_SHA256_H
#define TACZ_SHA256_H

#include <stddef.h>
#include <stdint.h>

typedef struct {
    uint32_t state[8];
    uint64_t total;
    uint8_t buf[64];
    size_t buflen;
} tacz_sha256_ctx;

void tacz_sha256_init(tacz_sha256_ctx* c);
void tacz_sha256_update(tacz_sha256_ctx* c, const void* data, size_t n);
void tacz_sha256_final(tacz_sha256_ctx* c, uint8_t out[32]);
void tacz_sha256(const void* data, size_t n, uint8_t out[32]);

void tacz_hmac_sha256(const uint8_t* key, size_t keyLen,
                      const uint8_t* msg, size_t msgLen,
                      uint8_t out[32]);

#endif
