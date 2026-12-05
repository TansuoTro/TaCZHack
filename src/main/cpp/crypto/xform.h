#ifndef TACZ_XFORM_H
#define TACZ_XFORM_H

#include <stddef.h>
#include <stdint.h>

void tacz_xform_forward(uint8_t* p, size_t n, const uint8_t key[32], uint64_t nonce);
void tacz_xform_inverse(uint8_t* p, size_t n, const uint8_t key[32], uint64_t nonce);

#endif
