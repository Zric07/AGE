package com.example.engine.platform;

import java.nio.ByteBuffer;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.FunctionProvider;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libffi.FFICIF;
import org.lwjgl.system.libffi.FFIType;
import org.lwjgl.system.libffi.LibFFI;

final class Ffi {
    static final FFIType VOID = LibFFI.ffi_type_void;
    static final FFIType BOOL = LibFFI.ffi_type_uint8;
    static final FFIType INT = LibFFI.ffi_type_sint32;
    static final FFIType UINT = LibFFI.ffi_type_uint32;
    static final FFIType LONG = LibFFI.ffi_type_sint64;
    static final FFIType ULONG = LibFFI.ffi_type_uint64;
    static final FFIType FLOAT = LibFFI.ffi_type_float;
    static final FFIType POINTER = LibFFI.ffi_type_pointer;

    private Ffi() {
    }

    static final class Function {
        final String name;
        private final long address;
        private final FFICIF cif;
        private final FFIType result;
        private final FFIType[] arguments;
        private final ByteBuffer values;
        private final PointerBuffer pointers;
        private final ByteBuffer answer;
        private final PointerBuffer types;

        private Function(String name, long address, FFIType result, FFIType[] arguments) {
            this.name = name;
            this.address = address;
            this.result = result;
            this.arguments = arguments;
            this.cif = FFICIF.calloc();
            this.values = MemoryUtil.memCalloc(Math.max(8, arguments.length * 8));
            this.pointers = arguments.length == 0 ? null : MemoryUtil.memAllocPointer(arguments.length);
            this.answer = MemoryUtil.memCalloc(16);

            this.types = arguments.length == 0 ? null : MemoryUtil.memAllocPointer(arguments.length);

            for (int i = 0; i < arguments.length; i++) {
                types.put(i, arguments[i]);
                pointers.put(i, MemoryUtil.memAddress(values) + i * 8L);
            }

            int status = LibFFI.ffi_prep_cif(cif, LibFFI.FFI_DEFAULT_ABI, result, types);

            if (status != LibFFI.FFI_OK) {
                throw new IllegalStateException("Aufruf " + name + " nicht vorbereitet: " + status);
            }
        }

        long call(long... args) {
            for (int i = 0; i < arguments.length; i++) {
                long value = i < args.length ? args[i] : 0L;
                FFIType type = arguments[i];

                if (type == FLOAT) {
                    values.putFloat(i * 8, Float.intBitsToFloat((int) value));
                } else if (type == BOOL) {
                    values.put(i * 8, (byte) value);
                } else if (type == INT || type == UINT) {
                    values.putInt(i * 8, (int) value);
                } else {
                    values.putLong(i * 8, value);
                }
            }

            answer.putLong(0, 0L);
            LibFFI.ffi_call(cif, address, answer, pointers);

            if (result == BOOL) {
                return answer.get(0) & 0xFF;
            }
            if (result == INT) {
                return answer.getInt(0);
            }
            if (result == UINT) {
                return answer.getInt(0) & 0xFFFFFFFFL;
            }
            if (result == FLOAT) {
                return Float.floatToRawIntBits(answer.getFloat(0));
            }
            return result == VOID ? 0L : answer.getLong(0);
        }

        boolean yes(long... args) {
            return call(args) != 0L;
        }
    }

    static Function find(FunctionProvider library, FFIType result, String name, FFIType... arguments) {
        long address = library.getFunctionAddress(name);
        return address == 0L ? null : new Function(name, address, result, arguments);
    }

    static Function first(FunctionProvider library, FFIType result, String[] names, FFIType... arguments) {
        for (String name : names) {
            Function found = find(library, result, name, arguments);

            if (found != null) {
                return found;
            }
        }
        return null;
    }

    static long text(String value) {
        return MemoryUtil.memAddress(MemoryUtil.memUTF8(value == null ? "" : value));
    }

    static void free(long address) {
        if (address != 0L) {
            MemoryUtil.nmemFree(address);
        }
    }

    static String read(long address) {
        return address == 0L ? "" : MemoryUtil.memUTF8(address);
    }
}
