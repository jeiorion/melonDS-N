#include "CpuAffinity.h"

#include <sched.h>
#include <unistd.h>
#include <cstdio>
#include <mutex>
#include <vector>

#include "MelonLog.h"

namespace CpuAffinity
{
    static const char* TAG = "CpuAffinity";

    static std::once_flag initFlag;
    static bool hasFastCores = false;
    static cpu_set_t fastCores;

    static long readMaxFrequency(int cpu)
    {
        char path[96];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", cpu);
        FILE* file = fopen(path, "r");
        if (!file)
            return -1;

        long frequency = -1;
        if (fscanf(file, "%ld", &frequency) != 1)
            frequency = -1;

        fclose(file);
        return frequency;
    }

    static void detectFastCores()
    {
        long cpuCount = sysconf(_SC_NPROCESSORS_CONF);
        if (cpuCount <= 1 || cpuCount > CPU_SETSIZE)
            return;

        std::vector<long> frequencies;
        long minFrequency = -1;
        long maxFrequency = -1;
        for (int cpu = 0; cpu < cpuCount; cpu++)
        {
            long frequency = readMaxFrequency(cpu);
            if (frequency <= 0)
            {
                // Some cores may be offline or unreadable: don't guess
                LOG_INFO(TAG, "Could not read the frequency of CPU %d, not pinning threads", cpu);
                return;
            }

            frequencies.push_back(frequency);
            if (minFrequency < 0 || frequency < minFrequency) minFrequency = frequency;
            if (frequency > maxFrequency) maxFrequency = frequency;
        }

        if (minFrequency == maxFrequency)
        {
            LOG_INFO(TAG, "All CPU cores have the same frequency, not pinning threads");
            return;
        }

        CPU_ZERO(&fastCores);
        int fastCoreCount = 0;
        for (int cpu = 0; cpu < cpuCount; cpu++)
        {
            if (frequencies[cpu] > minFrequency)
            {
                CPU_SET(cpu, &fastCores);
                fastCoreCount++;
            }
        }

        hasFastCores = fastCoreCount > 0;
        LOG_INFO(TAG, "Using %d fast CPU cores out of %ld", fastCoreCount, cpuCount);
    }

    void pinCurrentThreadToFastCores()
    {
        std::call_once(initFlag, detectFastCores);
        if (!hasFastCores)
            return;

        // 0 = the calling thread
        if (sched_setaffinity(0, sizeof(fastCores), &fastCores) != 0)
            LOG_WARN(TAG, "Failed to set the thread affinity");
    }
}
