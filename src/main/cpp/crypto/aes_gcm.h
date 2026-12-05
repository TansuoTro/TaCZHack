#ifndef TACZ_AES_GCM_H
#define TACZ_AES_GCM_H

#include <stddef.h>
#include <stdint.h>

int tacz_aes_gcm_encrypt(const uint8_t key[32], const uint8_t iv[12],
                         const uint8_t* aad, size_t aadLen,
                         const uint8_t* pt, size_t ptLen,
                         uint8_t* ct, uint8_t tag[16]);

int tacz_aes_gcm_decrypt(const uint8_t key[32], const uint8_t iv[12],
                         const uint8_t* aad, size_t aadLen,
                         const uint8_t* ct, size_t ctLen,
                         const uint8_t tag[16],
                         uint8_t* pt);

#endif
