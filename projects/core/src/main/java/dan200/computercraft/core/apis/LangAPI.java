// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.apis;

import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.ILuaCallback;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.lua.MethodResult;
import dan200.computercraft.core.lang.CompileResult;
import dan200.computercraft.core.lang.Diagnostic;
import dan200.computercraft.core.lang.LanguageCompiler;
import dan200.computercraft.core.lang.Languages;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The compilers for other languages, for the programs which run them ({@code ruby}, {@code rust}, {@code python}...).
 * <p>
 * This is a module rather than a global: {@code require "cc.internal.lang"}. Compiling never touches files or the
 * world; it turns one string into another.
 * <p>
 * On a computer, compiles run on a background thread and the calling program waits for an event, so a long compile
 * never stops the computer for running too long without yielding, and Ctrl+T stops it.
 */
public class LangAPI implements ILuaAPI {
    private static final String EVENT = "lang_compiled";

    private static final int MAX_RUNNING = 8;

    private static final long UNCLAIMED_NANOS = TimeUnit.SECONDS.toNanos(2);

    private final @Nullable IAPIEnvironment environment;
    private final Map<Integer, CompletableFuture<?>> running = new ConcurrentHashMap<>();
    private final Map<Integer, Long> finished = new ConcurrentHashMap<>();
    private int nextId;

    public LangAPI(@Nullable IAPIEnvironment environment) {
        this.environment = environment;
    }

    public LangAPI() {
        this(null);
    }

    @Override
    public String[] getNames() {
        return new String[0];
    }

    @Override
    public @Nullable String getModuleName() {
        return "cc.internal.lang";
    }

    @Override
    public void shutdown() {
        for (var future : running.values()) future.cancel(false);
        running.clear();
        finished.clear();
    }

    /**
     * Compile a program to Lua.
     * <p>
     * Events which arrive while the program compiles are queued again once it is done. A caller which keeps events
     * itself (see {@code cc.internal.lang_breathe}) can ask for them instead: queued again, they would reach the
     * programs running next to it (in {@code parallel} or {@code multishell}) a second time.
     *
     * @param language  The language's id, such as {@code "ruby"}.
     * @param source    The program.
     * @param chunkName The name for the Lua chunk, such as {@code "@/hello.rb"}.
     * @param keep      Whether to return the events which arrived meanwhile, rather than queue them again.
     * @return The Lua code and the problems found, when the compile finishes.
     * @throws LuaException If the language does not exist or the program is too large.
     * @cc.treturn string|nil The Lua code, or {@code nil} if the program has errors.
     * @cc.treturn table The problems found: {@code { line, column, end_line, end_column, severity, message }} tables.
     * @cc.treturn table|nil The events which arrived meanwhile, each packed like {@code table.pack}, when {@code keep}
     * is true.
     */
    @LuaFunction
    public final MethodResult compile(
        String language, ByteBuffer source, Optional<String> chunkName, Optional<Boolean> keep
    ) throws LuaException {
        var compiler = find(language);
        var text = decode(source);
        var chunk = chunkName.orElse("=" + language);
        if (environment == null) return MethodResult.of(toLua(Languages.compile(compiler, text, chunk)));
        return await(() -> Languages.compileAsync(compiler, text, chunk), LangAPI::toLua, keep.orElse(false));
    }

    /**
     * Check a program for problems without compiling it.
     *
     * @param language The language's id.
     * @param source   The program.
     * @return The problems found, when the check finishes.
     * @throws LuaException If the language does not exist or the program is too large.
     * @cc.treturn table The problems found: {@code { line, column, end_line, end_column, severity, message }} tables.
     */
    @LuaFunction
    public final MethodResult check(String language, ByteBuffer source) throws LuaException {
        var compiler = find(language);
        var text = decode(source);
        if (environment == null) return MethodResult.of(problems(Languages.check(compiler, text)));
        return await(() -> Languages.checkAsync(compiler, text), found -> new Object[]{ problems(found) }, false);
    }

    /**
     * Find which language a file is written in, from its name.
     *
     * @param path The file's name or path.
     * @return The language's id, or {@code nil} if it is not one of these languages.
     */
    @LuaFunction
    public final @Nullable String language(String path) {
        var language = Languages.forFile(path);
        return language == null ? null : language.id();
    }

    /**
     * List the languages.
     *
     * @return A list of {@code { id, name, extensions }} tables.
     */
    @LuaFunction
    public final List<Map<String, Object>> languages() {
        var out = new ArrayList<Map<String, Object>>();
        for (var language : Languages.all()) {
            out.add(Map.of("id", language.id(), "name", language.name(), "extensions", language.extensions()));
        }
        return out;
    }

    private <T> MethodResult await(Supplier<CompletableFuture<T>> start, Function<T, Object[]> toLua, boolean keep) throws LuaException {
        var environment = this.environment;
        if (environment == null) throw new IllegalStateException("No computer to wait on");
        var now = System.nanoTime();
        finished.entrySet().removeIf(entry -> {
            if (now - entry.getValue() < UNCLAIMED_NANOS) return false;
            running.remove(entry.getKey());
            return true;
        });
        if (running.size() >= MAX_RUNNING) {
            throw new LuaException("Too many programs are compiling at once on this computer (the limit is " + MAX_RUNNING + ")");
        }

        var id = ++nextId;
        var future = start.get();
        running.put(id, future);
        future.whenComplete((result, error) -> {
            if (running.containsKey(id)) finished.put(id, System.nanoTime());
            if (error == null) environment.queueEvent(EVENT, id);
        });
        return new Wait<>(environment, id, future, toLua, keep).pull;
    }

    private void claim(int id) {
        running.remove(id);
        finished.remove(id);
    }

    /**
     * Waits for one compile. Every other event which arrives meanwhile (a key typed while the program compiles, an
     * event queued before it started) is kept and queued again once the compile is done, so the program still gets it.
     * Ctrl+T stops the compile.
     *
     * @param <T> The type of the compile's result.
     */
    private final class Wait<T> implements ILuaCallback {
        private static final int MAX_HELD = 256;

        final MethodResult pull = MethodResult.pullEventRaw(null, this);
        private final IAPIEnvironment environment;
        private final int id;
        private final CompletableFuture<T> future;
        private final Function<T, Object[]> toLua;
        private final boolean keep;
        private final List<@Nullable Object[]> held = new ArrayList<>();

        Wait(IAPIEnvironment environment, int id, CompletableFuture<T> future, Function<T, Object[]> toLua, boolean keep) {
            this.environment = environment;
            this.id = id;
            this.future = future;
            this.toLua = toLua;
            this.keep = keep;
        }

        @Override
        public MethodResult resume(@Nullable Object[] event) throws LuaException {
            if (event.length >= 1 && "terminate".equals(event[0])) {
                claim(id);
                future.cancel(false);
                requeue();
                throw new LuaException("Terminated", 0);
            }

            if (event.length >= 1 && EVENT.equals(event[0])) {
                if (event.length >= 2 && event[1] instanceof Number n && n.intValue() == id && future.isDone()) {
                    claim(id);
                    var result = future.getNow(null);
                    var values = result == null ? new @Nullable Object[]{ null, List.of() } : toLua.apply(result);
                    if (!keep) {
                        requeue();
                        return MethodResult.of(values);
                    }
                    var withEvents = Arrays.copyOf(values, values.length + 1);
                    withEvents[values.length] = heldEvents();
                    return MethodResult.of(withEvents);
                }
                return pull;
            }

            if (held.size() < MAX_HELD) held.add(event);
            return pull;
        }

        private List<Map<Object, @Nullable Object>> heldEvents() {
            var out = new ArrayList<Map<Object, @Nullable Object>>(held.size());
            for (var event : held) {
                var packed = new HashMap<Object, @Nullable Object>();
                for (var i = 0; i < event.length; i++) packed.put(i + 1, event[i]);
                packed.put("n", event.length);
                out.add(packed);
            }
            held.clear();
            return out;
        }

        private void requeue() {
            for (var event : held) {
                if (event.length >= 1 && event[0] instanceof String name) {
                    environment.queueEvent(name, Arrays.copyOfRange(event, 1, event.length));
                }
            }
            held.clear();
        }
    }

    private static Object[] toLua(CompileResult result) {
        var lua = result.lua();
        var problems = problems(result.diagnostics());
        return new Object[]{ lua == null ? null : ByteBuffer.wrap(lua.getBytes(StandardCharsets.ISO_8859_1)), problems };
    }

    private static LanguageCompiler find(String language) throws LuaException {
        var compiler = Languages.byId(language);
        if (compiler == null) throw new LuaException("Unknown language '" + language + "'");
        return compiler;
    }

    private static String decode(ByteBuffer source) throws LuaException {
        if (source.remaining() > Languages.MAX_SOURCE) {
            throw new LuaException("Program is too large (the limit is " + (Languages.MAX_SOURCE / 1024) + " KiB)");
        }
        var bytes = new byte[source.remaining()];
        source.get(bytes);
        return new String(bytes, StandardCharsets.ISO_8859_1);
    }

    private static List<Map<String, Object>> problems(List<Diagnostic> diagnostics) {
        var out = new ArrayList<Map<String, Object>>(diagnostics.size());
        for (var diagnostic : diagnostics) {
            var problem = new HashMap<String, Object>();
            problem.put("line", diagnostic.line());
            problem.put("column", diagnostic.column());
            problem.put("end_line", diagnostic.endLine());
            problem.put("end_column", diagnostic.endColumn());
            problem.put("severity", diagnostic.isError() ? "error" : "warning");
            problem.put("message", diagnostic.message());
            out.add(problem);
        }
        return out;
    }
}
