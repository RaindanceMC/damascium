#!/usr/bin/env python3
"""Takes the memory of an NVIDIA card until only so many megabytes are left, like other programs may do, and keeps it until it is stopped.

tools/duel/full-card.py 500 &
tools/duel.sh full damascium
kill %1
"""

import ctypes
import signal
import sys

MEGABYTE = 1 << 20
PART = 32 * MEGABYTE


def check(result: int) -> None:
    if result != 0:
        sys.exit(f"CUDA error {result}")


def free(cuda: ctypes.CDLL) -> int:
    left, everything = ctypes.c_size_t(), ctypes.c_size_t()
    check(cuda.cuMemGetInfo_v2(ctypes.byref(left), ctypes.byref(everything)))
    return left.value


def main() -> None:
    wanted = int(sys.argv[1]) * MEGABYTE
    cuda = ctypes.CDLL("libcuda.so.1")
    device, context, part = ctypes.c_int(), ctypes.c_void_p(), ctypes.c_uint64()
    check(cuda.cuInit(0))
    check(cuda.cuDeviceGet(ctypes.byref(device), 0))
    check(cuda.cuCtxCreate_v2(ctypes.byref(context), 0, device))
    while free(cuda) > wanted + PART and cuda.cuMemAlloc_v2(ctypes.byref(part), ctypes.c_size_t(PART)) == 0:
        pass
    print(f"{free(cuda) // MEGABYTE} MB left", flush=True)
    signal.pause()


if __name__ == "__main__":
    main()
