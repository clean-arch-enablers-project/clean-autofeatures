package com.cae.clean_autofeatures.autoverify;

/** Determines when Autoverify reports the failures it finds. */
public enum VerificationMode {

    /** Stops verification and throws on the first failure. */
    EAGER,

    /** Continues checking and reports all collected failures together at the end. */
    FULL
}
