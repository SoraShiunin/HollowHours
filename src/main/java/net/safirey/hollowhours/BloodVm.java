package net.safirey.hollowhours;

import com.dylibso.chicory.runtime.ExportFunction;
import com.dylibso.chicory.runtime.Instance;
import com.dylibso.chicory.runtime.Memory;
import com.dylibso.chicory.wasm.Parser;
import com.dylibso.chicory.wasm.WasmModule;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;

/**
 * One active import-free Wasm instance per plugin class loader. Only the server
 * thread calls it. There are no callbacks into Bukkit during a Blood call.
 * Consequently frame slices can share one aligned arena between calls.
 */
final class BloodVm {
    private static final int CAPACITY = 256 * 1024;
    private final Thread owner = Thread.currentThread();
    private final WasmModule module;
    private final ArrayList<Binding> bindings = new ArrayList<>();
    private Instance instance;
    private Memory memory;
    private int base;
    private int used;

    BloodVm() {
        try (InputStream input = BloodVm.class.getResourceAsStream("/hollow.wasm")) {
            if (input == null) throw new IllegalStateException("Missing hollow.wasm");
            module = Parser.parse(input);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        start();
    }

    private void start() {
        Instance next = Instance.builder(module).build();
        next.export("__wasm_call_ctors").apply();
        int address = (int) next.export("blood_alloc").apply(CAPACITY, 16)[0];
        if (address <= 0) throw new IllegalStateException("Blood scratch allocation failed");
        for (Binding binding : bindings) binding.target = next.export(binding.name);
        memory = next.memory();
        base = address;
        instance = next;
    }

    // The generated methods cache these handles. A trap retires the whole
    // Blood instance, so all handles must switch together before the next call.
    private final class Binding implements ExportFunction {
        final String name;
        ExportFunction target;

        Binding(String name) {
            this.name = name;
            this.target = instance.export(name);
        }

        @Override public long[] apply(long... args) {
            try {
                return target.apply(args);
            } catch (RuntimeException | Error failure) {
                instance = null;
                memory = null;
                for (Binding binding : bindings) binding.target = null;
                // Propagate the original failure without retrying the scene
                // or copying partially written slices back to Java.
                throw failure;
            }
        }
    }

    ExportFunction bind(String name) {
        Binding binding = new Binding(name);
        bindings.add(binding);
        return binding;
    }

    void begin() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("Blood called off the server thread");
        if (instance == null) start();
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
