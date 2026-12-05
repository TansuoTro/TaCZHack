#ifndef TACZ_PE_MAPPER_H
#define TACZ_PE_MAPPER_H

#include <stddef.h>
#include <stdint.h>

typedef void* (*tacz_dll_main_fn)(void* hinst, uint32_t reason, void* reserved);
typedef void* (*tacz_export_fn)(void);

typedef struct {
    void* base;
    size_t size;
    tacz_dll_main_fn entry;
} tacz_mapped_image;

int tacz_map_pe(const uint8_t* pe, size_t peLen, tacz_mapped_image* out);
void* tacz_pe_get_export(void* base, const char* name);
void tacz_unmap_pe(tacz_mapped_image* img);

#endif
