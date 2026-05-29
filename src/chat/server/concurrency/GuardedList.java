package chat.server.concurrency;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * ArrayList thread-safe usando ReentrantReadWriteLock.
 */
public class GuardedList<E> {

    private final ArrayList<E> list = new ArrayList<>();
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();

    public void add(E element) {
        rwLock.writeLock().lock();
        try {
            list.add(element);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public E get(int index) {
        rwLock.readLock().lock();
        try {
            return list.get(index);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public int size() {
        rwLock.readLock().lock();
        try {
            return list.size();
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public List<E> snapshot() {
        rwLock.readLock().lock();
        try {
            return new ArrayList<>(list);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public List<E> subListFrom(int fromIndex) {
        rwLock.readLock().lock();
        try {
            if (fromIndex >= list.size()) return new ArrayList<>();
            return new ArrayList<>(list.subList(fromIndex, list.size()));
        } finally {
            rwLock.readLock().unlock();
        }
    }
}
