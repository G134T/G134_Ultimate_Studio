package com.g134.studio.util;

import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.software.os.OSFileStore;

public final class SystemStats {
    private final SystemInfo si = new SystemInfo();
    private final CentralProcessor cpu = si.getHardware().getProcessor();
    private long[] prevTicks = cpu.getSystemCpuLoadTicks();

    public Snapshot snapshot() {
        double load = cpu.getSystemCpuLoadBetweenTicks(prevTicks) * 100.0;
        prevTicks = cpu.getSystemCpuLoadTicks();
        GlobalMemory mem = si.getHardware().getMemory();
        long ramTotal = mem.getTotal();
        long ramUsed = ramTotal - mem.getAvailable();
        long diskTotal = 0;
        long diskFree = 0;
        for (OSFileStore store : si.getOperatingSystem().getFileSystem().getFileStores()) {
            diskTotal += store.getTotalSpace();
            diskFree += store.getUsableSpace();
        }
        long diskUsed = Math.max(0, diskTotal - diskFree);
        return new Snapshot(
                Math.max(0, Math.min(100, (int) Math.round(load))),
                percent(ramUsed, ramTotal),
                ramUsed,
                ramTotal,
                percent(diskUsed, diskTotal),
                diskUsed,
                diskTotal
        );
    }

    private static int percent(long used, long total) {
        if (total <= 0) {
            return 0;
        }
        return (int) Math.round(used * 100.0 / total);
    }

    public static String humanBytes(long bytes) {
        if (bytes >= 1L << 30) {
            return String.format("%.1f GB", bytes / 1073741824.0);
        }
        if (bytes >= 1L << 20) {
            return String.format("%.0f MB", bytes / 1048576.0);
        }
        if (bytes >= 1L << 10) {
            return String.format("%.0f KB", bytes / 1024.0);
        }
        return bytes + " B";
    }

    public record Snapshot(
            int cpuPercent,
            int ramPercent,
            long ramUsed,
            long ramTotal,
            int diskPercent,
            long diskUsed,
            long diskTotal
    ) {
    }
}
