package chat.server.concurrency;

import java.util.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * HashSet thread-safe usando ReentrantReadWriteLock.
 */
public class GuardedSet<E> {

    private final HashSet<E> set = new HashSet<>();
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();

    public boolean add(E element) {
        rwLock.writeLock().lock();
        try {
            return set.add(element);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public boolean remove(E element) {
        rwLock.writeLock().lock();
        try {
            return set.remove(element);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public boolean contains(E element) {
        rwLock.readLock().lock();
        try {
            return set.contains(element);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public int size() {
        rwLock.readLock().lock();
        try {
            return set.size();
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public Set<E> snapshot() {
        rwLock.readLock().lock();
        try {
            return new HashSet<>(set);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public List<E> toList() {
        rwLock.readLock().lock();
        try {
            return new ArrayList<>(set);
        } finally {
            rwLock.readLock().unlock();
        }
    }
}
