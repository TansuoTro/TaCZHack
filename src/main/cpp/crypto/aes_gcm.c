#include "aes_gcm.h"

#include <windows.h>
#include <bcrypt.h>

#ifndef BCRYPT_INIT_AUTH_MODE_INFO
#define BCRYPT_INIT_AUTH_MODE_INFO(info) RtlZeroMemory((info), sizeof(BCRYPT_AUTHENTICATED_CIPHER_MODE_INFO))
#endif

int tacz_aes_gcm_encrypt(const uint8_t key[32], const uint8_t iv[12],
                         const uint8_t* aad, size_t aadLen,
                         const uint8_t* pt, size_t ptLen,
                         uint8_t* ct, uint8_t tag[16])
{
    BCRYPT_ALG_HANDLE alg = NULL;
    BCRYPT_KEY_HANDLE hkey = NULL;
    NTSTATUS st;
    int ret = -1;

    if (!BCRYPT_SUCCESS(BCryptOpenAlgorithmProvider(&alg, BCRYPT_AES_ALGORITHM, NULL, 0))) return -1;
    if (!BCRYPT_SUCCESS(BCryptSetProperty(alg, BCRYPT_CHAINING_MODE,
                                          (PUCHAR)BCRYPT_CHAIN_MODE_GCM,
                                          sizeof(BCRYPT_CHAIN_MODE_GCM), 0))) goto done;
    if (!BCRYPT_SUCCESS(BCryptGenerateSymmetricKey(alg, &hkey, NULL, 0,
                                                   (PUCHAR)key, 32, 0))) goto done;

    BCRYPT_AUTHENTICATED_CIPHER_MODE_INFO info;
    BCRYPT_INIT_AUTH_MODE_INFO(info);
    info.pbNonce = (PUCHAR)iv;
    info.cbNonce = 12;
    info.pbTag = tag;
    info.cbTag = 16;
    info.pbAuthData = (PUCHAR)aad;
    info.cbAuthData = (ULONG)aadLen;

    ULONG outLen = 0;
    st = BCryptEncrypt(hkey, (PUCHAR)pt, (ULONG)ptLen, &info,
                       NULL, 0, ct, (ULONG)ptLen, &outLen, 0);
    if (BCRYPT_SUCCESS(st) && outLen == ptLen) ret = 0;

done:
    if (hkey) BCryptDestroyKey(hkey);
    if (alg) BCryptCloseAlgorithmProvider(alg, 0);
    return ret;
}

int tacz_aes_gcm_decrypt(const uint8_t key[32], const uint8_t iv[12],
                         const uint8_t* aad, size_t aadLen,
                         const uint8_t* ct, size_t ctLen,
                         const uint8_t tag[16],
                         uint8_t* pt)
{
    BCRYPT_ALG_HANDLE alg = NULL;
    BCRYPT_KEY_HANDLE hkey = NULL;
    NTSTATUS st;
    int ret = -1;

    if (!BCRYPT_SUCCESS(BCryptOpenAlgorithmProvider(&alg, BCRYPT_AES_ALGORITHM, NULL, 0))) return -1;
    if (!BCRYPT_SUCCESS(BCryptSetProperty(alg, BCRYPT_CHAINING_MODE,
                                          (PUCHAR)BCRYPT_CHAIN_MODE_GCM,
                                          sizeof(BCRYPT_CHAIN_MODE_GCM), 0))) goto done;
    if (!BCRYPT_SUCCESS(BCryptGenerateSymmetricKey(alg, &hkey, NULL, 0,
                                                   (PUCHAR)key, 32, 0))) goto done;

    BCRYPT_AUTHENTICATED_CIPHER_MODE_INFO info;
    BCRYPT_INIT_AUTH_MODE_INFO(info);
    info.pbNonce = (PUCHAR)iv;
    info.cbNonce = 12;
    info.pbTag = (PUCHAR)tag;
    info.cbTag = 16;
    info.pbAuthData = (PUCHAR)aad;
    info.cbAuthData = (ULONG)aadLen;

    ULONG outLen = 0;
    st = BCryptDecrypt(hkey, (PUCHAR)ct, (ULONG)ctLen, &info,
                       NULL, 0, pt, (ULONG)ctLen, &outLen, 0);
    if (BCRYPT_SUCCESS(st) && outLen == ctLen) ret = 0;

done:
    if (hkey) BCryptDestroyKey(hkey);
    if (alg) BCryptCloseAlgorithmProvider(alg, 0);
    return ret;
}
