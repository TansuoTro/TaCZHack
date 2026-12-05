#include <stdio.h>
#include <stdlib.h>

#include "crypto/crypto.h"

static const unsigned char SEED[] = {
    0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x88,
    0x99, 0xaa, 0xbb, 0xcc, 0xdd, 0xee, 0x01, 0x02,
    0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0a,
    0x0b, 0x0c, 0x0d, 0x0e, 0x0f, 0x10, 0x12, 0x13
};

static int read_file(const char* path, unsigned char** out, size_t* outLen)
{
    FILE* f = fopen(path, "rb");
    if (!f) return -1;
    fseek(f, 0, SEEK_END);
    long n = ftell(f);
    fseek(f, 0, SEEK_SET);
    if (n <= 0) { fclose(f); return -1; }
    unsigned char* b = (unsigned char*)malloc((size_t)n);
    if (!b) { fclose(f); return -1; }
    if (fread(b, 1, (size_t)n, f) != (size_t)n) {
        fclose(f);
        free(b);
        return -1;
    }
    fclose(f);
    *out = b;
    *outLen = (size_t)n;
    return 0;
}

static void emit(FILE* f, const char* name, const unsigned char* p, size_t n)
{
    fprintf(f, "static const unsigned char %s[] = {", name);
    for (size_t i = 0; i < n; i++) {
        if (i % 16 == 0) fprintf(f, "\n    ");
        fprintf(f, "0x%02x,", p[i]);
    }
    fprintf(f, "\n};\n");
    fprintf(f, "static const unsigned int %s_len = %uu;\n\n", name, (unsigned)n);
}

int main(int argc, char** argv)
{
    if (argc < 3) {
        fprintf(stderr, "usage: pack_payload <in.dll> <out.h>\n");
        return 1;
    }

    unsigned char* pe = NULL;
    size_t peLen = 0;
    if (read_file(argv[1], &pe, &peLen) != 0) {
        fprintf(stderr, "cannot read %s\n", argv[1]);
        return 2;
    }

    unsigned char* blob = NULL;
    size_t blobLen = 0;
    if (tacz_payload_encrypt(pe, peLen, SEED, sizeof(SEED), &blob, &blobLen) != 0) {
        fprintf(stderr, "encrypt failed\n");
        free(pe);
        return 3;
    }

    FILE* f = fopen(argv[2], "w");
    if (!f) {
        fprintf(stderr, "cannot write %s\n", argv[2]);
        tacz_payload_free(blob);
        free(pe);
        return 4;
    }

    fprintf(f, "#pragma once\n\n");
    emit(f, "g_payload_blob", blob, blobLen);
    emit(f, "g_payload_seed", SEED, sizeof(SEED));
    fclose(f);

    printf("packed %zu -> %zu\n", peLen, blobLen);
    tacz_payload_free(blob);
    free(pe);
    return 0;
}
