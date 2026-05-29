package chat.server.concurrency;

import java.util.LinkedList;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Fila de mensagens limitada usando Lock + Condition manuais.
 * Usada como fila de saída por cliente para lidar com slow clients:
 * o enqueue nunca bloqueia — se cheia, descarta a mensagem mais antiga.
 * O dequeue bloqueia até haver algo disponível.
 */
public class MessageQueue<E> {

    private final LinkedList<E> queue = new LinkedList<>();
    private final int capacity;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notEmpty = lock.newCondition();
    private volatile boolean closed = false;

    public MessageQueue(int capacity) {
        this.capacity = capacity;
    }

    public MessageQueue() {
        this(1000);
    }

    public void enqueue(E item) {
        lock.lock();
        try {
            if (closed) return;
            while (queue.size() >= capacity) {
                queue.removeFirst();
            }
            queue.addLast(item);
            notEmpty.signal();
        } finally {
            lock.unlock();
        }
    }

    public E dequeue() throws InterruptedException {
        lock.lock();
        try {
            while (queue.isEmpty() && !closed) {
                notEmpty.await();
            }
            if (queue.isEmpty()) return null;
            return queue.removeFirst();
        } finally {
            lock.unlock();
        }
    }

    public void close() {
        lock.lock();
        try {
            closed = true;
            notEmpty.signalAll();
        } finally {
            lock.unlock();
        }
    }

    public boolean isClosed() {
        return closed;
    }

    public int size() {
        lock.lock();
        try {
            return queue.size();
        } finally {
            lock.unlock();
        }
    }
}
