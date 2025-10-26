package com.perftest.util;

import org.springframework.stereotype.Component;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class QueryCounter {
    private static final ThreadLocal<AtomicInteger> queryCount = ThreadLocal.withInitial(AtomicInteger::new);
    
    public void reset() {
        queryCount.get().set(0);
    }
    
    public void increment() {
        queryCount.get().incrementAndGet();
    }
    
    public int getCount() {
        return queryCount.get().get();
    }
    
    public void clear() {
        queryCount.remove();
    }
}

