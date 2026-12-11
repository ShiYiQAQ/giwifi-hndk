package com.lnnu.giwifi.net;

/** 可打断的认证令牌：{@link #cancel()} 幂等，回调只执行一次。 */
public final class CancelToken {

    private final Object lock = new Object();
    private final java.util.List<Runnable> callbacks = new java.util.ArrayList<>();
    private boolean cancelled;

    public boolean isCancelled() {
        synchronized (lock) {
            return cancelled;
        }
    }

    public void throwIfCancelled() throws AuthCancelledException {
        if (isCancelled()) throw new AuthCancelledException();
    }

    public void onCancel(Runnable callback) {
        boolean runNow;
        synchronized (lock) {
            runNow = cancelled;
            if (!runNow) callbacks.add(callback);
        }
        if (runNow) callback.run();
    }

    public void cancel() {
        java.util.List<Runnable> pending;
        synchronized (lock) {
            if (cancelled) return;
            cancelled = true;
            pending = new java.util.ArrayList<>(callbacks);
            callbacks.clear();
        }
        for (Runnable r : pending) r.run();
    }
}
