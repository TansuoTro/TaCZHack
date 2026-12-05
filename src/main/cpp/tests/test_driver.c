#include <windows.h>
#include <stdio.h>

typedef int (*fn_install)(void);
typedef int (*fn_version)(void);
typedef void* (*fn_create)(int);
typedef void (*fn_destroy)(void*);
typedef const char* (*fn_status)(void*);

int main(void)
{
    HMODULE h = LoadLibraryA("tacz_driver.dll");
    if (!h) {
        printf("LoadLibrary failed %lu\n", GetLastError());
        return 1;
    }

    fn_install install = (fn_install)GetProcAddress(h, "tp_install");
    fn_version version = (fn_version)GetProcAddress(h, "tp_version");
    fn_create create = (fn_create)GetProcAddress(h, "tp_create");
    fn_destroy destroy = (fn_destroy)GetProcAddress(h, "tp_destroy");
    fn_status status = (fn_status)GetProcAddress(h, "tp_status");

    if (!install || !version || !create || !destroy || !status) {
        printf("missing exports\n");
        return 2;
    }

    int r = install();
    printf("install=%d\n", r);
    if (r) return 3;

    printf("version=%d\n", version());

    void* core = create(0);
    printf("core=%p status=%s\n", core, status(core));
    destroy(core);

    printf("DRIVER PASS\n");
    return 0;
}
