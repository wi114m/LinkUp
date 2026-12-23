package edu.linkup.utils;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemoryLayout;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.StructLayout;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.VarHandle;
import java.nio.charset.StandardCharsets;

/**
 * Захищене сховище ОС для невеликих секретів (токен сесії, ключ сховища секретних чатів) — аналог
 * Keychain на Apple. На Windows це DPAPI ({@code CryptProtectData}): дані шифруються ключем, похідним
 * від облікового запису Windows, і розшифрувати їх може лише цей користувач на цьому комп'ютері.
 * Скопійований на інший ПК файл або інший обліковий запис Windows його не прочитає.
 *
 * <p>Раніше токен шифрувався ключем з імені користувача й MAC-адреси (обидва публічні) із сіллю
 * в тій самій теці — будь-яка програма могла його відновити.
 *
 * <p>Виклик WinAPI — через Foreign Function API, як у {@link ScreenGuard}. На Linux працює
 * {@link LinuxKeystore}. На інших системах {@link #available()} повертає false, і викликач
 * лишається на своєму старому механізмі.
 */
public final class OsKeystore {

    /** Не показувати жодних системних вікон (сесія може працювати без інтерактивного входу). */
    private static final int CRYPTPROTECT_UI_FORBIDDEN = 0x1;
    /** Додаткова «ентропія»: інша програма того ж користувача без неї не розшифрує наш блоб через DPAPI. */
    private static final byte[] ENTROPY = "LinkUp/OsKeystore/v1".getBytes(StandardCharsets.UTF_8);

    /** typedef struct { DWORD cbData; BYTE *pbData; } DATA_BLOB; */
    private static final StructLayout BLOB = MemoryLayout.structLayout(
            ValueLayout.JAVA_INT.withName("cbData"),
            MemoryLayout.paddingLayout(4),
            ValueLayout.ADDRESS.withName("pbData"));
    private static final VarHandle CB = BLOB.varHandle(MemoryLayout.PathElement.groupElement("cbData"));
    private static final VarHandle PB = BLOB.varHandle(MemoryLayout.PathElement.groupElement("pbData"));

    private static MethodHandle protect, unprotect, localFree;
    private static boolean unavailable;
    private static final LinuxKeystore LINUX = Os.LINUX
            ? new LinuxKeystore(java.nio.file.Path.of(System.getProperty("user.home"), ".linkup"), new LinuxKeystore.SecretTool()) : null;

    private OsKeystore() {}

    private static synchronized boolean init() {
        if (unavailable) return false;
        if (protect != null) return true;
        try {
            if (!System.getProperty("os.name", "").toLowerCase().contains("win")) { unavailable = true; return false; }
            Linker linker = Linker.nativeLinker();
            SymbolLookup crypt32 = SymbolLookup.libraryLookup("crypt32", Arena.global());
            SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", Arena.global());
            // BOOL CryptProtectData(DATA_BLOB* in, LPCWSTR descr, DATA_BLOB* entropy, PVOID reserved,
            //                       CRYPTPROTECT_PROMPTSTRUCT* prompt, DWORD flags, DATA_BLOB* out)
            FunctionDescriptor fd = FunctionDescriptor.of(ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                    ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS);
            protect = linker.downcallHandle(crypt32.find("CryptProtectData").orElseThrow(), fd);
            // BOOL CryptUnprotectData(DATA_BLOB* in, LPWSTR* descr, DATA_BLOB* entropy, PVOID reserved,
            //                         CRYPTPROTECT_PROMPTSTRUCT* prompt, DWORD flags, DATA_BLOB* out)
            unprotect = linker.downcallHandle(crypt32.find("CryptUnprotectData").orElseThrow(), fd);
            localFree = linker.downcallHandle(kernel32.find("LocalFree").orElseThrow(),
                    FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            return true;
        } catch (Throwable t) {
            System.err.println("[keystore] DPAPI недоступний: " + t.getMessage());
            unavailable = true;
            return false;
        }
    }

    /** Чи є захищене сховище ОС на цій системі. */
    public static boolean available() {
        return LINUX != null || init();
    }

    /** Зашифрувати для поточного користувача ОС. */
    public static byte[] protect(byte[] plain) {
        return LINUX != null ? LINUX.protect(plain) : call(protect, plain, "protect");
    }

    /** Розшифрувати блоб, створений {@link #protect} цим самим користувачем ОС. */
    public static byte[] unprotect(byte[] blob) {
        return LINUX != null ? LINUX.unprotect(blob) : call(unprotect, blob, "unprotect");
    }

    private static byte[] call(MethodHandle fn, byte[] input, String what) {
        if (!init()) throw new IllegalStateException("DPAPI unavailable");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment in = blob(arena, input);
            MemorySegment entropy = blob(arena, ENTROPY);
            MemorySegment out = arena.allocate(BLOB);
            int ok = (int) fn.invokeExact(in, MemorySegment.NULL, entropy, MemorySegment.NULL,
                    MemorySegment.NULL, CRYPTPROTECT_UI_FORBIDDEN, out);
            if (ok == 0) throw new IllegalStateException("DPAPI " + what + " failed");
            int len = (int) CB.get(out, 0L);
            MemorySegment data = ((MemorySegment) PB.get(out, 0L)).reinterpret(len);
            try {
                return data.toArray(ValueLayout.JAVA_BYTE);
            } finally {
                // Результат DPAPI виділяє через LocalAlloc — звільняємо й затираємо до звільнення
                data.fill((byte) 0);
                MemorySegment ignored = (MemorySegment) localFree.invokeExact(data);
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException("DPAPI " + what + ": " + t.getMessage(), t);
        }
    }

    private static MemorySegment blob(Arena arena, byte[] bytes) {
        MemorySegment b = arena.allocate(BLOB);
        MemorySegment data = arena.allocate(Math.max(1, bytes.length));
        MemorySegment.copy(bytes, 0, data, ValueLayout.JAVA_BYTE, 0, bytes.length);
        CB.set(b, 0L, bytes.length);
        PB.set(b, 0L, data);
        return b;
    }
}
