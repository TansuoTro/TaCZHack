#include "crypto/crypto.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static int fails = 0;

#define CHECK(c) do { if (!(c)) { printf("FAIL line %d: %s\n", __LINE__, #c); fails++; } } while (0)

static int hexval(char c)
{
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
}

static int hexeq(const uint8_t* d, const char* hex)
{
    for (size_t i = 0; i < strlen(hex) / 2; i++) {
        int hi = hexval(hex[2 * i]);
        int lo = hexval(hex[2 * i + 1]);
        if (hi < 0 || lo < 0) return 0;
        if (d[i] != (uint8_t)((hi << 4) | lo)) return 0;
    }
    return 1;
}

static void fill(uint8_t* p, size_t n, uint8_t s)
{
    for (size_t i = 0; i < n; i++) {
        p[i] = (uint8_t)(s + i * 31);
    }
}

int main(void)
{
    setvbuf(stdout, NULL, _IONBF, 0);
    printf("stage sha\n");
    uint8_t out[32];

    tacz_sha256("abc", 3, out);
    CHECK(hexeq(out, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"));

    tacz_hmac_sha256((const uint8_t*)"key", 3,
                     (const uint8_t*)"The quick brown fox jumps over the lazy dog", 43, out);
    CHECK(hexeq(out, "f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8"));

    uint8_t xdata[300], xorig[300], xkey[32];
    fill(xdata, sizeof(xdata), 7);
    fill(xkey, sizeof(xkey), 3);
    memcpy(xorig, xdata, sizeof(xdata));
    tacz_xform_forward(xdata, sizeof(xdata), xkey, 0x1234);
    CHECK(memcmp(xdata, xorig, sizeof(xdata)) != 0);
    tacz_xform_inverse(xdata, sizeof(xdata), xkey, 0x1234);
    CHECK(memcmp(xdata, xorig, sizeof(xdata)) == 0);

    uint8_t akey[32], iv[12], pt[100], ct[100], tag[16], rt[100];
    fill(akey, sizeof(akey), 11);
    fill(iv, sizeof(iv), 5);
    fill(pt, sizeof(pt), 13);
    CHECK(tacz_aes_gcm_encrypt(akey, iv, NULL, 0, pt, sizeof(pt), ct, tag) == 0);
    CHECK(tacz_aes_gcm_decrypt(akey, iv, NULL, 0, ct, sizeof(ct), tag, rt) == 0);
    CHECK(memcmp(pt, rt, sizeof(pt)) == 0);
    tag[0] ^= 0x80;
    CHECK(tacz_aes_gcm_decrypt(akey, iv, NULL, 0, ct, sizeof(ct), tag, rt) != 0);

    uint8_t seed[24], salt[16], k1[32], x1[32], k2[32], x2[32];
    fill(seed, sizeof(seed), 17);
    fill(salt, sizeof(salt), 23);
    tacz_kdf_derive(seed, sizeof(seed), salt, 1000, k1, x1);
    tacz_kdf_derive(seed, sizeof(seed), salt, 1000, k2, x2);
    CHECK(memcmp(k1, k2, 32) == 0);
    CHECK(memcmp(x1, x2, 32) == 0);
    CHECK(memcmp(k1, x1, 32) != 0);

    uint8_t pe[1000], pob[2048];
    fill(pe, sizeof(pe), 29);
    uint8_t* blob = NULL;
    size_t blobLen = 0;
    CHECK(tacz_payload_encrypt(pe, sizeof(pe), seed, sizeof(seed), &blob, &blobLen) == 0);
    CHECK(blobLen > sizeof(tacz_payload_header));
    memcpy(pob, blob, blobLen);
    int plainLeak = 0;
    for (size_t i = sizeof(tacz_payload_header); i + 32 <= blobLen; i++) {
        if (memcmp(blob + i, pe, 32) == 0) plainLeak = 1;
    }
    CHECK(!plainLeak);

    uint8_t* back = NULL;
    size_t backLen = 0;
    CHECK(tacz_payload_decrypt(pob, blobLen, seed, sizeof(seed), &back, &backLen) == 0);
    CHECK(backLen == sizeof(pe));
    CHECK(memcmp(back, pe, sizeof(pe)) == 0);
    tacz_payload_free(blob);
    tacz_payload_free(back);

    if (fails == 0) {
        printf("ALL PASS\n");
        return 0;
    }
    printf("%d FAIL\n", fails);
    return 1;
}
