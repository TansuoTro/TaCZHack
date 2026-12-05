#include "xform.h"

#include <string.h>

static uint32_t rotl32(uint32_t x, int r)
{
    return (x << r) | (x >> (32 - r));
}

static uint32_t load32(const uint8_t* p)
{
    return (uint32_t)p[0] | ((uint32_t)p[1] << 8) | ((uint32_t)p[2] << 16) | ((uint32_t)p[3] << 24);
}

static void store32(uint8_t* p, uint32_t v)
{
    p[0] = (uint8_t)v;
    p[1] = (uint8_t)(v >> 8);
    p[2] = (uint8_t)(v >> 16);
    p[3] = (uint8_t)(v >> 24);
}

static void qr(uint32_t* a, uint32_t* b, uint32_t* c, uint32_t* d)
{
    *a += *b; *d ^= *a; *d = rotl32(*d, 16);
    *c += *d; *b ^= *c; *b = rotl32(*b, 12);
    *a += *b; *d ^= *a; *d = rotl32(*d, 8);
    *c += *d; *b ^= *c; *b = rotl32(*b, 7);
}

static void arx_keystream(const uint8_t key[32], uint64_t nonce, uint32_t block, uint8_t out[64])
{
    uint32_t s[16];
    s[0] = load32(key);
    s[1] = load32(key + 4);
    s[2] = load32(key + 8);
    s[3] = load32(key + 12);
    s[4] = load32(key + 16);
    s[5] = load32(key + 20);
    s[6] = load32(key + 24);
    s[7] = load32(key + 28);
    s[8] = (uint32_t)nonce;
    s[9] = (uint32_t)(nonce >> 32);
    s[10] = block;
    s[11] = 0x9E3779B9u;
    s[12] = load32(key);
    s[13] = load32(key + 8);
    s[14] = load32(key + 16);
    s[15] = load32(key + 24);

    for (int i = 0; i < 12; i++) {
        qr(&s[0], &s[4], &s[8], &s[12]);
        qr(&s[1], &s[5], &s[9], &s[13]);
        qr(&s[2], &s[6], &s[10], &s[14]);
        qr(&s[3], &s[7], &s[11], &s[15]);
        qr(&s[0], &s[5], &s[10], &s[15]);
        qr(&s[1], &s[6], &s[11], &s[12]);
        qr(&s[2], &s[7], &s[8], &s[13]);
        qr(&s[3], &s[4], &s[9], &s[14]);
    }

    for (int i = 0; i < 16; i++) {
        store32(out + 4 * i, s[i]);
    }
}

static void derive_sbox(const uint8_t key[32], uint8_t sbox[256])
{
    for (int i = 0; i < 256; i++) {
        sbox[i] = (uint8_t)i;
    }
    uint32_t seed = load32(key) ^ load32(key + 4) ^ load32(key + 8) ^ load32(key + 12);
    for (int i = 255; i > 0; i--) {
        seed = seed * 1664525u + 1013904223u;
        int j = (int)(seed % (uint32_t)(i + 1));
        uint8_t t = sbox[i];
        sbox[i] = sbox[j];
        sbox[j] = t;
    }
}

static void rotate_left(uint8_t* p, size_t n, int r)
{
    if (n == 0 || r == 0) return;
    r %= (int)n;
    uint8_t tmp[64];
    size_t m = n < 64 ? n : 64;
    memcpy(tmp, p, m);
    for (size_t i = 0; i < m; i++) {
        p[i] = tmp[(i + (size_t)r) % m];
    }
}

static void rotate_right(uint8_t* p, size_t n, int r)
{
    if (n == 0 || r == 0) return;
    r %= (int)n;
    rotate_left(p, n, (int)n - r);
}

void tacz_xform_forward(uint8_t* p, size_t n, const uint8_t key[32], uint64_t nonce)
{
    uint8_t sbox[256];
    derive_sbox(key, sbox);

    size_t blocks = (n + 63) / 64;
    for (size_t b = 0; b < blocks; b++) {
        size_t off = b * 64;
        size_t len = n - off < 64 ? n - off : 64;
        uint8_t ks[64];
        arx_keystream(key, nonce, (uint32_t)b, ks);
        for (size_t i = 0; i < len; i++) {
            p[off + i] ^= ks[i];
        }
        for (size_t i = 0; i < len; i++) {
            p[off + i] = sbox[p[off + i]];
        }
        rotate_left(p + off, len, key[off % 32] & 7);
    }
}

void tacz_xform_inverse(uint8_t* p, size_t n, const uint8_t key[32], uint64_t nonce)
{
    uint8_t sbox[256];
    uint8_t inv[256];
    derive_sbox(key, sbox);
    for (int i = 0; i < 256; i++) {
        inv[sbox[i]] = (uint8_t)i;
    }

    size_t blocks = (n + 63) / 64;
    for (size_t b = 0; b < blocks; b++) {
        size_t off = b * 64;
        size_t len = n - off < 64 ? n - off : 64;
        rotate_right(p + off, len, key[off % 32] & 7);
        for (size_t i = 0; i < len; i++) {
            p[off + i] = inv[p[off + i]];
        }
        uint8_t ks[64];
        arx_keystream(key, nonce, (uint32_t)b, ks);
        for (size_t i = 0; i < len; i++) {
            p[off + i] ^= ks[i];
        }
    }
}
