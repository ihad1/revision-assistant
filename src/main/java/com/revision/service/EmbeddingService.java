package com.revision.service;

public interface EmbeddingService {

    float[] embed(String text);

    int dimension();

    boolean isAvailable();

}
