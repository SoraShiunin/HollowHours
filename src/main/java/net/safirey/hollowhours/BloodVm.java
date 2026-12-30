package net.safirey.hollowhours;

import com.dylibso.chicory.runtime.ExportFunction;
import com.dylibso.chicory.runtime.Instance;
import com.dylibso.chicory.runtime.Memory;
import com.dylibso.chicory.wasm.Parser;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

/**
 * One import-free Wasm instance per plugin class loader. Only the server
 * thread calls it. There are no callbacks into Bukkit during a Blood call.
 * Consequently frame slices can share one aligned arena between calls.
 */
final class BloodVm {
    private static final int CAPACITY = 256 * 1024;
    private final Thread owner = Thread.currentThread();
    private final Instance instance;
    private final Memory memory;
    private final int base;
    private int used;

    BloodVm() {
        try (InputStream module = BloodVm.class.getResourceAsStream("/hollow.wasm")) {
            if (module == null) throw new IllegalStateException("Missing hollow.wasm");
            instance = Instance.builder(Parser.parse(module)).build();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        bind("__wasm_call_ctors").apply();
        memory = instance.memory();
        base = (int) bind("blood_alloc").apply(CAPACITY, 16)[0];
        if (base <= 0) throw new IllegalStateException("Blood scratch allocation failed");
    }

    ExportFunction bind(String name) {
        return instance.export(name);
    }

    void begin() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Blood called off the server thread");
        used = 0;
    }

    private int reserve(int elements, int stride) {
        if (elements > (CAPACITY - used) / stride) {
            throw new IllegalArgumentException("Frame exceeds the Blood scratch buffer");
        }
        int start = base + used;
        used += (elements * stride + 15) & ~15;
        return start;
    }

    int put(int[] data) {
        int p = reserve(data.length, 4);
        for (int i = 0; i < data.length; i++) memory.writeI32(p + i * 4, data[i]);
        return p;
    }
    int put(long[] data) {
        int p = reserve(data.length, 8);
        for (int i = 0; i < data.length; i++) memory.writeLong(p + i * 8, data[i]);
        return p;
    }
    int put(double[] data) {
        int p = reserve(data.length, 8);
        for (int i = 0; i < data.length; i++) memory.writeF64(p + i * 8, data[i]);
        return p;
    }
    void get(int p, int[] data) {
        for (int i = 0; i < data.length; i++) data[i] = memory.readInt(p + i * 4);
    }
    void get(int p, long[] data) {
        for (int i = 0; i < data.length; i++) data[i] = memory.readLong(p + i * 8);
    }
    void get(int p, double[] data) {
        for (int i = 0; i < data.length; i++) data[i] = memory.readDouble(p + i * 8);
    }
}
