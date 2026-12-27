package com.github.lrsegura.hybridworkcalendar.ui;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** A program that never runs: it ends at once with what the test says, or only when it is ended. */
final class FakeProcess extends Process {

    /** Every command it was asked to run. */
    final List<List<String>> commands = new ArrayList<>();
    /** Thrown instead of starting. */
    IOException startFailure;
    /** Counted down by the first wait, for tests that interrupt it. */
    final CountDownLatch waiting = new CountDownLatch(1);

    private final CountDownLatch ended = new CountDownLatch(1);
    private final InputStream output;
    private final int exitCode;
    private volatile boolean destroyed;
    private volatile boolean outputClosed;

    private FakeProcess(int exitCode, InputStream output) {
        this.exitCode = exitCode;
        this.output = output;
    }

    static FakeProcess ending(int exitCode, String output) {
        return ending(exitCode, new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8)));
    }

    static FakeProcess ending(int exitCode, InputStream output) {
        FakeProcess process = new FakeProcess(exitCode, output);
        process.ended.countDown();
        return process;
    }

    /** Runs, without a word, until it is destroyed. */
    static FakeProcess hanging() {
        CountDownLatch[] end = new CountDownLatch[1];
        FakeProcess process = new FakeProcess(143, new InputStream() {
            @Override
            public int read() throws IOException {
                try {
                    end[0].await();
                } catch (InterruptedException exception) {
                    throw new IOException(exception);
                }
                return -1;
            }
        });
        end[0] = process.ended;
        return process;
    }

    Process start(List<String> command) throws IOException {
        commands.add(command);
        if (startFailure != null) {
            throw startFailure;
        }
        return this;
    }

    boolean wasDestroyed() {
        return destroyed;
    }

    boolean isOutputClosed() {
        return outputClosed;
    }

    @Override
    public OutputStream getOutputStream() {
        return new ByteArrayOutputStream();
    }

    @Override
    public InputStream getInputStream() {
        return new FilterInputStream(output) {
            @Override
            public void close() {
                outputClosed = true;
            }
        };
    }

    @Override
    public InputStream getErrorStream() {
        return InputStream.nullInputStream();
    }

    @Override
    public int waitFor() throws InterruptedException {
        waiting.countDown();
        ended.await();
        return exitCode;
    }

    @Override
    public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
        waiting.countDown();
        return ended.await(timeout, unit);
    }

    @Override
    public int exitValue() {
        if (isAlive()) {
            throw new IllegalThreadStateException();
        }
        return exitCode;
    }

    @Override
    public boolean isAlive() {
        return ended.getCount() > 0;
    }

    @Override
    public void destroy() {
        destroyed = true;
        ended.countDown();
    }

    @Override
    public Process destroyForcibly() {
        destroy();
        return this;
    }
}
