package com.cae.clean_autofeatures.autometrics;

/** Writes measurements produced by Autometrics to an application-selected destination. */
public interface MetricWriter {
    /**
     * Writes one completed workflow or step measurement.
     * @param metric the completed execution measurement
     */
    void writeMetric(Metric metric);
}
