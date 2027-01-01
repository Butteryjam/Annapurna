// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Future wrapper for Java background work: cancelling the Future also
 * flips the shared token, so work that already started stops at its
 * next token check, and a result that finishes after cancellation is
 * dropped (returned as null) instead of applied late.
 */
final class CancellableFuture<T> implements Future<T> {

    private final Future<T> delegate;
    private final AtomicBoolean token;

    CancellableFuture(Future<T> delegate, AtomicBoolean token) {
        this.delegate = delegate;
        this.token = token != null ? token : new AtomicBoolean(false);
    }

    static boolean isCancelled(AtomicBoolean token) {
        return token != null && token.get();
    }

    @Override
    public boolean cancel(boolean mayInterruptIfRunning) {
        token.set(true);
        return delegate.cancel(mayInterruptIfRunning);
    }

    @Override
    public boolean isCancelled() {
        return delegate.isCancelled();
    }

    @Override
    public boolean isDone() {
        return delegate.isDone();
    }

    @Override
    public T get() throws InterruptedException, ExecutionException {
        T result = delegate.get();
        return token.get() ? null : result;
    }

    @Override
    public T get(long timeout, TimeUnit unit)
            throws InterruptedException, ExecutionException, TimeoutException {
        T result = delegate.get(timeout, unit);
        return token.get() ? null : result;
    }
}
