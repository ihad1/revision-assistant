package com.revision.ai;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.nio.LongBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public class Embedder implements AutoCloseable {

    public static final int DIM = 512;

    private final OrtEnvironment env;
    private final OrtSession session;
    private final HuggingFaceTokenizer tokenizer;
    private final boolean hasTokenTypeIds;
    private final boolean available;

    private Embedder(OrtEnvironment env, OrtSession session, HuggingFaceTokenizer tokenizer,
                     boolean hasTokenTypeIds) {
        this.env = env;
        this.session = session;
        this.tokenizer = tokenizer;
        this.hasTokenTypeIds = hasTokenTypeIds;
        this.available = true;
    }

    private Embedder() {
        this.env = null;
        this.session = null;
        this.tokenizer = null;
        this.hasTokenTypeIds = false;
        this.available = false;
    }

    public static Embedder load(Path dir) throws Exception {
        Path modelPath = dir.resolve("model.onnx");
        Path tokenizerPath = dir.resolve("tokenizer.json");
        if (!Files.isReadable(modelPath) || !Files.isReadable(tokenizerPath)) {
            throw new IllegalStateException("缺少模型文件：" + dir);
        }
        OrtEnvironment env = OrtEnvironment.getEnvironment();
        OrtSession session;
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            session = env.createSession(modelPath.toString(), options);
        }
        HuggingFaceTokenizer tokenizer = HuggingFaceTokenizer.builder()
                .optTokenizerPath(tokenizerPath)
                .optAddSpecialTokens(true)
                .optTruncation(true)
                .optMaxLength(512)
                .build();
        boolean hasTokenTypeIds = session.getInputNames().contains("token_type_ids");
        return new Embedder(env, session, tokenizer, hasTokenTypeIds);
    }

    public static Embedder unavailable() {
        return new Embedder();
    }

    public boolean isAvailable() {
        return available;
    }

    public int dimension() {
        return DIM;
    }

    public float[] embed(String text) {
        if (!available) {
            throw new IllegalStateException("Embedding 模型未加载");
        }
        try {
            Encoding encoding = tokenizer.encode(text);
            long[] ids = encoding.getIds();
            long[] attention = encoding.getAttentionMask();
            int length = ids.length;
            long[] shape = {1, length};
            Map<String, OnnxTensor> inputs = new HashMap<>();
            try (OnnxTensor idsTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape);
                 OnnxTensor maskTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(attention), shape)) {
                inputs.put("input_ids", idsTensor);
                inputs.put("attention_mask", maskTensor);
                if (hasTokenTypeIds) {
                    long[] typeIds = encoding.getTypeIds();
                    try (OnnxTensor typeTensor = OnnxTensor.createTensor(env, LongBuffer.wrap(typeIds), shape)) {
                        inputs.put("token_type_ids", typeTensor);
                        return run(inputs);
                    }
                }
                return run(inputs);
            }
        } catch (OrtException e) {
            throw new IllegalStateException("向量化失败", e);
        }
    }

    private float[] run(Map<String, OnnxTensor> inputs) throws OrtException {
        try (OrtSession.Result result = session.run(inputs)) {
            float[][][] output = (float[][][]) result.get(0).getValue();
            float[] vector = output[0][0];
            if (vector.length != DIM) {
                throw new IllegalStateException("向量维度应为 512，实际 " + vector.length);
            }
            return l2Normalize(vector);
        }
    }

    private float[] l2Normalize(float[] vector) {
        double sum = 0;
        for (float v : vector) {
            sum += (double) v * v;
        }
        float norm = (float) Math.sqrt(sum);
        if (norm == 0f) {
            return vector;
        }
        float[] out = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            out[i] = vector[i] / norm;
        }
        return out;
    }

    @Override
    public void close() {
        try {
            if (session != null) {
                session.close();
            }
            if (tokenizer != null) {
                tokenizer.close();
            }
        } catch (Exception ignored) {
        }
    }

}
