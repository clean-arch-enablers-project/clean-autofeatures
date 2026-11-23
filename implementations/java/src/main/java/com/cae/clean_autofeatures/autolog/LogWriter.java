package com.cae.clean_autofeatures.autolog;

/** Writes Autolog output to an application-selected destination. */
public interface LogWriter {

    /**
     * Writes an informational message.
     * @param info the message
     */
    void writeInfo(String info);
    /**
     * Writes a warning message.
     * @param warning the message
     */
    void writeWarning(String warning);
    /**
     * Writes an error message.
     * @param error the message
     */
    void writeError(String error);

}
