package chat.server.concurrency;

import java.util.*;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * HashMap thread-safe usando ReentrantReadWriteLock.
 * Substitui ConcurrentHashMap conforme requisitos do projeto.
 *
 * Leituras (get, containsKey, size) adquirem read lock.
 * Escritas (put, remove, computeIfAbsent) adquirem write lock.
 */
public class GuardedMap<K, V> {

    private final HashMap<K, V> map = new HashMap<>();
    private final ReentrantReadWriteLock rwLock = new ReentrantReadWriteLock();

    public V get(K key) {
        rwLock.readLock().lock();
        try {
            return map.get(key);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public V put(K key, V value) {
        rwLock.writeLock().lock();
        try {
            return map.put(key, value);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public V remove(K key) {
        rwLock.writeLock().lock();
        try {
            return map.remove(key);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public boolean remove(K key, V value) {
        rwLock.writeLock().lock();
        try {
            return map.remove(key, value);
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public boolean containsKey(K key) {
        rwLock.readLock().lock();
        try {
            return map.containsKey(key);
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public int size() {
        rwLock.readLock().lock();
        try {
            return map.size();
        } finally {
            rwLock.readLock().unlock();
        }
    }

    /**
     * Computa atomicamente um valor se ausente.
     * Usa double-checked locking: read lock primeiro, write lock se necessário.
     */
    public V computeIfAbsent(K key, Function<K, V> mappingFunction) {
        rwLock.readLock().lock();
        try {
            V existing = map.get(key);
            if (existing != null) return existing;
        } finally {
            rwLock.readLock().unlock();
        }

        rwLock.writeLock().lock();
        try {
            V existing = map.get(key);
            if (existing != null) return existing;
            V newValue = mappingFunction.apply(key);
            map.put(key, newValue);
            return newValue;
        } finally {
            rwLock.writeLock().unlock();
        }
    }

    public List<V> valuesSnapshot() {
        rwLock.readLock().lock();
        try {
            return new ArrayList<>(map.values());
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public Set<K> keysSnapshot() {
        rwLock.readLock().lock();
        try {
            return new HashSet<>(map.keySet());
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public List<Map.Entry<K, V>> entriesSnapshot() {
        rwLock.readLock().lock();
        try {
            return new ArrayList<>(map.entrySet());
        } finally {
            rwLock.readLock().unlock();
        }
    }

    public void forEach(BiConsumer<K, V> action) {
        List<Map.Entry<K, V>> snapshot = entriesSnapshot();
        for (Map.Entry<K, V> entry : snapshot) {
            action.accept(entry.getKey(), entry.getValue());
        }
    }
}
