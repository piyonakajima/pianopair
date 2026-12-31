package android.os;

import java.util.Comparator;
import java.util.PriorityQueue;

/** Advances virtual time explicitly. Equal deadlines preserve FIFO order. */
public final class Handler {
    private static class Task {
        final long due, sequence;
        final Runnable work;

        Task(long due, long sequence, Runnable work) {
            this.due = due;
            this.sequence = sequence;
            this.work = work;
        }
    }

    private final Looper looper = new Looper();
    private long next;
    private final PriorityQueue<Task> pending = new PriorityQueue<>(
            Comparator.comparingLong((Task t) -> t.due).thenComparingLong(t -> t.sequence));
    public boolean closed;

    public Looper getLooper() {
        return looper;
    }

    public boolean post(Runnable work) {
        return postDelayed(work, 0);
    }

    public boolean postDelayed(Runnable work, long delay) {
        if (closed) return false;
        pending.add(new Task(SystemClock.now + delay, next++, work));
        return true;
    }

    public void removeCallbacks(Runnable work) {
        pending.removeIf(t -> t.work == work);
    }

    public boolean idle() {
        return pending.isEmpty();
    }

    public void drain() {
        advance(0);
    }

    public void advance(long ms) {
        long end = SystemClock.now + ms;
        while (!pending.isEmpty() && pending.peek().due <= end) {
            Task task = pending.remove();
            SystemClock.now = task.due;
            Looper old = Looper.current;
            Looper.current = looper;
            try {
                task.work.run();
            } finally {
                Looper.current = old;
            }
        }
        SystemClock.now = end;
    }
}
