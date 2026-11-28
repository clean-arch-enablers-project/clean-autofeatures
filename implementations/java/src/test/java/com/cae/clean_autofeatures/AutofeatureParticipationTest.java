package com.cae.clean_autofeatures;

import com.cae.clean_autofeatures.autoauth.AutoauthEngine;
import com.cae.clean_autofeatures.autocache.AutocacheEngine;
import com.cae.clean_autofeatures.autodoc.AutodocEngine;
import com.cae.clean_autofeatures.autolog.AutologEngine;
import com.cae.clean_autofeatures.autometrics.AutometricsEngine;
import com.cae.clean_autofeatures.autonotify.AutonotifyEngine;
import com.cae.clean_autofeatures.autoverify.AutoverifyEngine;
import com.cae.clean_execution_context.ExecutionContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class AutofeatureParticipationTest {

    @Test
    void exposesEachEngineUnderItsExecutionPhase() {
        assertInstanceOf(PreExecutionAutofeature.class, AutoverifyEngine.SINGLETON);
        assertInstanceOf(PreExecutionAutofeature.class, AutoauthEngine.SINGLETON);
        assertInstanceOf(DuringExecutionAutofeature.class, AutocacheEngine.SINGLETON);
        assertInstanceOf(PostExecutionAutofeature.class, AutologEngine.SINGLETON);
        assertInstanceOf(PostExecutionAutofeature.class, AutometricsEngine.SINGLETON);
        assertInstanceOf(PostExecutionAutofeature.class, AutonotifyEngine.SINGLETON);
        assertInstanceOf(DuringDeliveryAutofeature.class, AutodocEngine.SINGLETON);
    }

    @Test
    void authorizationPlaceholderAcceptsAStartedContext() {
        var context = ExecutionContext.of("request-42");
        var flow = context.startInnerFlowAsLocal("place-order");
        ExecutionContextBasedAutofeature authorization = AutoauthEngine.SINGLETON;

        assertDoesNotThrow(() -> authorization.run(context));
        flow.complete();
    }
}
