package de.f4ked.data_center_addon.ai;

import java.time.LocalDate;
import java.util.Locale;

/**
 * What an AI job is about. Every era of AI brings its own jobs, and the newer ones are bigger: the size is
 * given in accelerator cards of the day ({@link AiMarket#referenceCompute}), so a job of 1998 and one of
 * 2023 keep the same number of cards busy although the cards are thousands of times faster.
 * <p>
 * Training jobs need a fixed amount of compute by a deadline and pay at the end; inference jobs need a steady
 * rate of compute for a number of days and pay every day it is met.
 */
public enum AiJobKind {
    // classic machine learning, on the first accelerator cards
    SPAM_FILTER(Era.CLASSIC, true, 1, 3),
    OCR(Era.CLASSIC, true, 1, 4),
    RECOMMENDATIONS(Era.CLASSIC, false, 1, 3),
    // computing on graphics cards
    SPEECH_RECOGNITION(Era.GPGPU, true, 2, 8),
    FRAUD_DETECTION(Era.GPGPU, false, 2, 6),
    // deep learning
    IMAGE_RECOGNITION(Era.DEEP_LEARNING, true, 4, 16),
    TRANSLATION(Era.DEEP_LEARNING, false, 3, 12),
    // transformers
    LANGUAGE_MODEL(Era.TRANSFORMER, true, 8, 32),
    CHAT_ASSISTANT(Era.TRANSFORMER, false, 6, 24),
    // generative AI
    FOUNDATION_MODEL(Era.GENERATIVE, true, 16, 64),
    IMAGE_GENERATION(Era.GENERATIVE, false, 12, 48);

    /** The eras of AI, each from a date on. */
    public enum Era {
        CLASSIC(LocalDate.of(1990, 1, 1)),
        GPGPU(LocalDate.of(2006, 1, 1)),
        DEEP_LEARNING(LocalDate.of(2012, 1, 1)),
        TRANSFORMER(LocalDate.of(2017, 6, 1)),
        GENERATIVE(LocalDate.of(2022, 11, 1));

        public final LocalDate from;

        Era(LocalDate from) {
            this.from = from;
        }

        public String key() {
            return "data_center_addon.ai.era." + name().toLowerCase(Locale.ROOT);
        }

        /** The kind of own model trained in this era, e.g. "language model". */
        public String modelKey() {
            return "data_center_addon.ai.model.kind." + name().toLowerCase(Locale.ROOT);
        }

        /** The era of a date. */
        public static Era of(LocalDate date) {
            Era era = CLASSIC;
            for (Era e : values()) {
                if (!date.isBefore(e.from)) {
                    era = e;
                }
            }
            return era;
        }
    }

    public final Era era;
    public final boolean training;
    /** Accelerator cards of the day the job keeps busy, at least and at most. */
    public final int minCards, maxCards;

    AiJobKind(Era era, boolean training, int minCards, int maxCards) {
        this.era = era;
        this.training = training;
        this.minCards = minCards;
        this.maxCards = maxCards;
    }

    public String key() {
        return "data_center_addon.ai.job." + name().toLowerCase(Locale.ROOT);
    }

    public boolean existsOn(LocalDate date) {
        return !date.isBefore(era.from);
    }

    public static AiJobKind of(int ordinal) {
        AiJobKind[] all = values();
        return all[Math.max(0, Math.min(all.length - 1, ordinal))];
    }
}
