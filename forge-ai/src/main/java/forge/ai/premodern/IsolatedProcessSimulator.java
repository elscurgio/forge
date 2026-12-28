package forge.ai.premodern;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs a configured worker in a separate JVM. Each line is a request ID, a tab and a codec payload.
 * The worker writes only protocol replies to stdout. A timed-out worker is killed before fallback.
 */
public final class IsolatedProcessSimulator implements Simulator, AutoCloseable {
    public interface Codec {
        String encode(Request request);
        Reply decode(String payload);
    }

    public record Reply(Map<Action.Key, Integer> scores, int successors, boolean complete) {}

    private final List<String> command;
    private final Codec codec;
    private final Map<String, String> environment;
    private final long timeoutNanos;
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "premodern-simulator-io");
        thread.setDaemon(true);
        return thread;
    });

    private Process worker;
    private BufferedWriter input;
    private BufferedReader output;
    private long sequence;
    private boolean closed;

    public IsolatedProcessSimulator(List<String> command, Codec codec, Duration timeout) {
        this(command, codec, timeout, Map.of());
    }

    public IsolatedProcessSimulator(List<String> command, Codec codec, Duration timeout,
                                    Map<String, String> environment) {
        this.command = List.copyOf(command);
        this.environment = Map.copyOf(environment);
        this.codec = Objects.requireNonNull(codec);
        this.timeoutNanos = timeout.toNanos();
        if (this.command.isEmpty() || timeoutNanos <= 0) {
            throw new IllegalArgumentException("Expected a worker command and positive timeout");
        }
    }

    @Override
    public synchronized Evaluation evaluate(Request request) {
        if (closed) {
            throw new IllegalStateException("Premodern simulation transport is closed");
        }
        long id = ++sequence;
        String payload = codec.encode(request);
        if (payload.indexOf('\n') >= 0 || payload.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("Worker request must fit on one line");
        }
        try {
            startWorker();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot start Premodern simulation worker", e);
        }
        // Pin both streams to this worker. Later requests cannot inherit its IO.
        BufferedWriter writer = input;
        BufferedReader reader = output;
        var exchange = io.submit(() -> {
            writer.write(id + "\t" + payload);
            writer.newLine();
            writer.flush();
            return reader.readLine();
        });
        try {
            String line = exchange.get(timeoutNanos, TimeUnit.NANOSECONDS);
            String prefix = id + "\t";
            if (line == null || !line.startsWith(prefix)) {
                throw new IllegalStateException("Unexpected Premodern simulation reply");
            }
            Reply reply = codec.decode(line.substring(prefix.length()));
            return request.result(reply.scores(), reply.successors(), reply.complete());
        } catch (TimeoutException e) {
            exchange.cancel(true);
            stopWorker();
            throw new DecisionSearch.TimedOut();
        } catch (InterruptedException e) {
            exchange.cancel(true);
            try {
                stopWorker();
            } finally {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Premodern simulation interrupted", e);
        } catch (ExecutionException e) {
            stopWorker();
            throw new IllegalStateException("Premodern simulation transport failed", e.getCause());
        } catch (RuntimeException e) {
            stopWorker();
            throw e;
        }
    }

    private void startWorker() throws IOException {
        if (worker != null && worker.isAlive()) {
            return;
        }
        var builder = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD);
        builder.environment().putAll(environment);
        worker = builder.start();
        input = new BufferedWriter(new OutputStreamWriter(worker.getOutputStream(), StandardCharsets.UTF_8));
        output = new BufferedReader(new InputStreamReader(worker.getInputStream(), StandardCharsets.UTF_8));
    }

    private void stopWorker() {
        if (worker == null) {
            return;
        }
        var stopped = worker.destroyForcibly();
        worker = null;
        input = null;
        output = null;
        try {
            if (!stopped.waitFor(2, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Premodern simulation worker did not stop");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while stopping Premodern simulation worker", e);
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        try {
            stopWorker();
        } finally {
            io.shutdownNow();
        }
    }
}
