package com.cae.clean_autofeatures.autocache;

/** Strategies for choosing cache entries to evict when the cache exceeds capacity. */
public enum AutocacheEvictionTypes {

    /** Evict the least frequently used entry first. */
    LFU,

    /** Evict the least recently used entry first. */
    LRU
}
