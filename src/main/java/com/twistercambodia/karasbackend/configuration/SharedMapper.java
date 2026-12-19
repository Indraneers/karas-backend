package com.twistercambodia.karasbackend.configuration;

import org.modelmapper.ModelMapper;

/**
 * One default ModelMapper for DTO constructors. A new ModelMapper re-inspects every
 * class it maps, which cost ~30 ms per sale row when each DTO made its own.
 * map() is thread-safe once a type map exists.
 */
public final class SharedMapper {
    public static final ModelMapper INSTANCE = new ModelMapper();

    private SharedMapper() {}
}
