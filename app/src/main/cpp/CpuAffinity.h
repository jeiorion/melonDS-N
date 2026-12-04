#ifndef CPUAFFINITY_H
#define CPUAFFINITY_H

namespace CpuAffinity
{
    // Restricts the calling thread to the fastest CPU cores (every core except those of the slowest cluster), so that
    // the emulator and 3D render threads do not end up on the slow "little" cores of big.LITTLE processors. Does
    // nothing on processors whose cores all run at the same maximum frequency or if the frequencies cannot be read.
    void pinCurrentThreadToFastCores();
}

#endif //CPUAFFINITY_H
