#include "payload.h"
#include "aes_gcm.h"
#include "kdf.h"
#include "xform.h"

#include <windows.h>
#include <bcrypt.h>

#include <stdlib.h>
#include <string.h>

#define HEADER_SIZE sizeof(tacz_payload_header)
#define XFORM_NONCE 0ull

static int random_bytes(uint8_t* p, size_t n)
{
    return BCRYPT_SUCCESS(BCryptGenRandom(NULL, p, (ULONG)n, BCRYPT_USE_SYSTEM_PREFERRED_RNG)) ? 0 : -1;
}

int tacz_payload_encrypt(const uint8_t* pe, size_t peLen,
                         const uint8_t* seed, size_t seedLen,
                         uint8_t** outBlob, size_t* outLen)
{
    if (!pe || peLen == 0 || !outBlob || !outLen) return -1;

    uint8_t salt[16], iv[12];
    if (random_bytes(salt, sizeof(salt)) || random_bytes(iv, sizeof(iv))) return -1;

    uint8_t dek[32], xkey[32];
    tacz_kdf_derive(seed, seedLen, salt, TACZ_KDF_ITERATIONS, dek, xkey);

    uint8_t* tmp = (uint8_t*)malloc(peLen);
    uint8_t* ct = (uint8_t*)malloc(peLen);
    if (!tmp || !ct) {
        free(tmp);
        free(ct);
        return -1;
    }
    memcpy(tmp, pe, peLen);
    tacz_xform_forward(tmp, peLen, xkey, XFORM_NONCE);

    uint8_t tag[16];
    if (tacz_aes_gcm_encrypt(dek, iv, NULL, 0, tmp, peLen, ct, tag)) {
        free(tmp);
        free(ct);
        return -1;
    }

    size_t blobLen = HEADER_SIZE + peLen;
    uint8_t* blob = (uint8_t*)malloc(blobLen);
    if (!blob) {
        free(tmp);
        free(ct);
        return -1;
    }

    tacz_payload_header* h = (tacz_payload_header*)blob;
    h->magic = TACZ_PAYLOAD_MAGIC;
    h->version = TACZ_PAYLOAD_VERSION;
    h->flags = 0;
    h->origSize = (uint32_t)peLen;
    h->cipherSize = (uint32_t)peLen;
    memcpy(h->salt, salt, 16);
    memcpy(h->iv, iv, 12);
    memcpy(h->tag, tag, 16);
    memset(h->wrappedKey, 0, 32);
    h->xformId = 1;
    memcpy(blob + HEADER_SIZE, ct, peLen);

    free(tmp);
    free(ct);
    *outBlob = blob;
    *outLen = blobLen;
    return 0;
}

int tacz_payload_decrypt(const uint8_t* blob, size_t blobLen,
                         const uint8_t* seed, size_t seedLen,
                         uint8_t** outPe, size_t* outLen)
{
    if (!blob || blobLen < HEADER_SIZE || !outPe || !outLen) return -1;

    const tacz_payload_header* h = (const tacz_payload_header*)blob;
    if (h->magic != TACZ_PAYLOAD_MAGIC) return -2;
    if (h->version != TACZ_PAYLOAD_VERSION) return -2;
    if (h->cipherSize != h->origSize) return -3;
    if (h->xformId != 1) return -3;
    if (blobLen < HEADER_SIZE + (size_t)h->cipherSize) return -4;

    uint8_t dek[32], xkey[32];
    tacz_kdf_derive(seed, seedLen, h->salt, TACZ_KDF_ITERATIONS, dek, xkey);

    uint8_t* tmp = (uint8_t*)malloc(h->cipherSize);
    if (!tmp) return -1;

    const uint8_t* ct = blob + HEADER_SIZE;
    if (tacz_aes_gcm_decrypt(dek, h->iv, NULL, 0, ct, h->cipherSize, h->tag, tmp)) {
        free(tmp);
        return -5;
    }

    tacz_xform_inverse(tmp, h->cipherSize, xkey, XFORM_NONCE);
    *outPe = tmp;
    *outLen = h->origSize;
    return 0;
}

void tacz_payload_free(void* p)
{
    free(p);
}
