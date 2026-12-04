package com.example.waya.ingestion;

import java.util.ArrayList;
import java.util.List;

public class IngestionResult {

    private int imported = 0;
    private int skipped = 0;
    private int failed = 0;
    private final List<String> failureMessages = new ArrayList<>();

    public void imported() {
        imported++;
    }

    public void skipped() {
        skipped++;
    }

    public void failed(String message) {
        failed++;
        if (failureMessages.size() < 50) {
            failureMessages.add(message);
        }
    }

    public int getImported() {
        return imported;
    }

    public int getSkipped() {
        return skipped;
    }

    public int getFailed() {
        return failed;
    }

    public List<String> getFailureMessages() {
        return failureMessages;
    }

    public void merge(IngestionResult other) {
        this.imported += other.imported;
        this.skipped += other.skipped;
        this.failed += other.failed;
        this.failureMessages.addAll(other.failureMessages);
    }

    @Override
    public String toString() {
        return "imported=" + imported + ", skipped=" + skipped + ", failed=" + failed;
    }
}
