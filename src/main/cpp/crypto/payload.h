#ifndef TACZ_PAYLOAD_H
#define TACZ_PAYLOAD_H

#include <stddef.h>
#include <stdint.h>

#define TACZ_PAYLOAD_MAGIC 0x59415054u
#define TACZ_PAYLOAD_VERSION 1

#pragma pack(push, 1)
typedef struct {
    uint32_t magic;
    uint16_t version;
    uint16_t flags;
    uint32_t origSize;
    uint32_t cipherSize;
    uint8_t salt[16];
    uint8_t iv[12];
    uint8_t tag[16];
    uint8_t wrappedKey[32];
    uint32_t xformId;
} tacz_payload_header;
#pragma pack(pop)

int tacz_payload_encrypt(const uint8_t* pe, size_t peLen,
                         const uint8_t* seed, size_t seedLen,
                         uint8_t** outBlob, size_t* outLen);

int tacz_payload_decrypt(const uint8_t* blob, size_t blobLen,
                         const uint8_t* seed, size_t seedLen,
                         uint8_t** outPe, size_t* outLen);

void tacz_payload_free(void* p);

#endif
