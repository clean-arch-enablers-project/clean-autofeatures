package com.cae.clean_autofeatures.autodoc;

import com.cae.clean_autofeatures.DuringDeliveryAutofeature;

/** Placeholder for the delivery-time documentation engine. */
public class AutodocEngine implements DuringDeliveryAutofeature {

    /** Shared documentation placeholder. */
    public static final AutodocEngine SINGLETON = new AutodocEngine();

    /** Creates a documentation placeholder. */
    public AutodocEngine() {
    }
}
