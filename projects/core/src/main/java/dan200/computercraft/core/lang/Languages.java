// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.core.lang;

import dan200.computercraft.core.lang.c.CCompiler;
import dan200.computercraft.core.lang.cpp.CppCompiler;
import dan200.computercraft.core.lang.csharp.CSharpCompiler;
import dan200.computercraft.core.lang.golang.GoCompiler;
import dan200.computercraft.core.lang.java.JavaCompiler;
import dan200.computercraft.core.lang.python.PythonCompiler;
import dan200.computercraft.core.lang.ruby.RubyCompiler;
import dan200.computercraft.core.lang.rust.RustCompiler;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class Languages {
    private static final Logger LOG = LoggerFactory.getLogger(Languages.class);

    public static final int MAX_SOURCE = 1024 * 1024;

    private static final List<LanguageCompiler> ALL = List.of(
        new PythonCompiler(), new RubyCompiler(), new RustCompiler(), new GoCompiler(), new JavaCompiler(),
        new CSharpCompiler(), new CCompiler(), new CppCompiler()
    );

    private Languages() {
    }

    public static final int TIME_LIMIT_SECONDS = 30;

    private static final int MAX_QUEUED = 64;

    private static final String BUSY = "The compiler is busy with other programs. Try again in a moment.";

    private static final String TIMED_OUT = "Compiling took longer than " + TIME_LIMIT_SECONDS + " seconds and was stopped.";

    private static final ThreadPoolExecutor EXECUTOR = new ThreadPoolExecutor(
        2, 2, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(MAX_QUEUED), task -> {
            var thread = new Thread(null, task, "Language compiler", 64L * 1024 * 1024);
            thread.setDaemon(true);
            return thread;
        }
    );

    private static final ScheduledThreadPoolExecutor TIMER = new ScheduledThreadPoolExecutor(1, task -> {
        var thread = new Thread(task, "Language compiler timer");
        thread.setDaemon(true);
        return thread;
    });

    static {
        TIMER.setRemoveOnCancelPolicy(true);
    }

    public static final class Cancelled extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Cancelled() {
            super("compile stopped", null, false, false);
        }
    }

    public static final class OutOfBudget extends RuntimeException {
        private static final long serialVersionUID = 1L;

        OutOfBudget() {
            super("compile used too much memory", null, false, false);
        }
    }

    public static final long MAX_ALLOCATION = 1024L * 1024 * 1024;

    private static final String TOO_BIG = "This program needs too much memory to compile.";

    private static final ThreadLocal<long @Nullable []> BUDGET = new ThreadLocal<>();

    private static volatile boolean measuring = true;

    public static void checkCancelled() {
        if (Thread.currentThread().isInterrupted()) throw new Cancelled();
        var budget = BUDGET.get();
        if (budget != null && (++budget[1] & 1023) == 0 && allocated() - budget[0] > MAX_ALLOCATION) throw new OutOfBudget();
    }

    static long allocated() {
        if (!measuring) return 0;
        try {
            return Allocation.bytes();
        } catch (LinkageError | UnsupportedOperationException e) {
            measuring = false;
            return 0;
        }
    }

    private static final class Allocation {
        private static final com.sun.management.@Nullable ThreadMXBean THREADS = ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean
            && bean.isThreadAllocatedMemorySupported() && bean.isThreadAllocatedMemoryEnabled() ? bean : null;

        static long bytes() {
            var threads = THREADS;
            if (threads == null) throw new UnsupportedOperationException();
            return threads.getCurrentThreadAllocatedBytes();
        }
    }

    private static boolean causedBy(Throwable error, Class<? extends Throwable> kind) {
        for (Throwable e = error; e != null; e = e.getCause()) {
            if (kind.isInstance(e)) return true;
            if (e.getCause() == e) break;
        }
        return false;
    }

    public static <T> T withBudget(Supplier<T> work) {
        var outer = BUDGET.get();
        BUDGET.set(new long[]{ allocated(), 0 });
        try {
            return work.get();
        } finally {
            BUDGET.set(outer);
        }
    }

    public static CompletableFuture<CompileResult> compileAsync(LanguageCompiler language, String source, String chunkName) {
        return inBackground(
            () -> compile(language, source, chunkName), CompileResult.failure(1, TIMED_OUT), CompileResult.failure(1, BUSY)
        );
    }

    public static CompletableFuture<List<Diagnostic>> checkAsync(LanguageCompiler language, String source) {
        return inBackground(() -> check(language, source), List.of(), List.of());
    }

    private static <T> CompletableFuture<T> inBackground(Supplier<T> work, T timedOut, T busy) {
        var future = new CompletableFuture<T>();
        Future<?> task;
        try {
            task = EXECUTOR.submit(() -> {
                if (!future.isDone()) future.complete(work.get());
            });
        } catch (RejectedExecutionException e) {
            future.complete(busy);
            return future;
        }

        var timer = TIMER.schedule(() -> {
            if (future.complete(timedOut)) task.cancel(true);
        }, TIME_LIMIT_SECONDS, TimeUnit.SECONDS);
        future.whenComplete((result, error) -> {
            timer.cancel(false);
            if (error != null) task.cancel(true);
        });
        return future;
    }

    public static List<LanguageCompiler> all() {
        return ALL;
    }

    public static @Nullable LanguageCompiler byId(String id) {
        for (var language : ALL) {
            if (language.id().equals(id)) return language;
        }
        return null;
    }

    public static @Nullable LanguageCompiler forFile(String fileName) {
        var slash = fileName.lastIndexOf('/');
        var name = slash < 0 ? fileName : fileName.substring(slash + 1);
        var dot = name.lastIndexOf('.');
        if (dot <= 0) return null;
        var extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        for (var language : ALL) {
            if (language.extensions().contains(extension)) return language;
        }
        return null;
    }

    public static CompileResult compile(LanguageCompiler language, String source, String chunkName) {
        if (source.length() > MAX_SOURCE) {
            return CompileResult.failure(1, "This program is too big to compile (the limit is " + (MAX_SOURCE / 1024) + " KiB).");
        }
        try {
            return withBudget(() -> language.compile(source, chunkName));
        } catch (Cancelled e) {
            return CompileResult.failure(1, TIMED_OUT);
        } catch (OutOfBudget | OutOfMemoryError e) {
            return CompileResult.failure(1, TOO_BIG);
        } catch (RuntimeException | StackOverflowError e) {
            if (causedBy(e, Cancelled.class)) return CompileResult.failure(1, TIMED_OUT);
            if (causedBy(e, OutOfBudget.class)) return CompileResult.failure(1, TOO_BIG);
            LOG.error("The {} compiler failed on {}", language.name(), chunkName, e);
            return CompileResult.failure(1, "The " + language.name() + " compiler ran into a problem of its own (" + e + "). Please report this.");
        }
    }

    public static List<Diagnostic> check(LanguageCompiler language, String source) {
        if (source.length() > MAX_SOURCE) return List.of();
        try {
            return withBudget(() -> language.check(source));
        } catch (Cancelled | OutOfBudget | OutOfMemoryError e) {
            return List.of();
        } catch (RuntimeException | StackOverflowError e) {
            if (causedBy(e, Cancelled.class) || causedBy(e, OutOfBudget.class)) return List.of();
            LOG.error("The {} compiler failed while checking", language.name(), e);
            return List.of();
        }
    }
}
