package com.gitz.aieditor;

import androidx.media3.common.util.Size;

import androidx.media3.common.OverlaySettings;
import androidx.media3.common.VideoCompositorSettings;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.StaticOverlaySettings;

import java.util.List;

/** Applies per-sequence alpha ramps for overlapping Cross Dissolve footage. */
@UnstableApi
public final class CrossDissolveVideoCompositorSettings implements VideoCompositorSettings {
    private final List<CrossDissolveVideoLayer> layers;

    public CrossDissolveVideoCompositorSettings(List<CrossDissolveVideoLayer> layers) {
        if (layers == null || layers.isEmpty()) {
            throw new IllegalArgumentException("At least one video layer is required.");
        }
        this.layers = layers;
    }

    @Override
    public Size getOutputSize(List<Size> inputSizes) {
        if (inputSizes == null || inputSizes.isEmpty()) {
            throw new IllegalArgumentException("Video compositor received no input sizes.");
        }
        Size largest = inputSizes.get(0);
        long largestArea = (long) largest.getWidth() * largest.getHeight();
        for (int i = 1; i < inputSizes.size(); i++) {
            Size candidate = inputSizes.get(i);
            long area = (long) candidate.getWidth() * candidate.getHeight();
            if (area > largestArea) {
                largest = candidate;
                largestArea = area;
            }
        }
        return largest;
    }

    @Override
    public OverlaySettings getOverlaySettings(int inputId, long presentationTimeUs) {
        if (inputId < 0 || inputId >= layers.size()) {
            return new StaticOverlaySettings.Builder().setAlphaScale(0f).build();
        }
        float alpha = layers.get(inputId).alphaAt(presentationTimeUs / 1_000L);
        return new StaticOverlaySettings.Builder().setAlphaScale(alpha).build();
    }
}
