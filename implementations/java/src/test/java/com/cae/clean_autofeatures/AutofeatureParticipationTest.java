package com.cae.clean_autofeatures;

import com.cae.clean_autofeatures.autolog.AutologEngine;
import com.cae.clean_autofeatures.autometrics.AutometricsEngine;
import com.cae.clean_autofeatures.autonotify.AutonotifyEngine;
import com.cae.clean_autofeatures.autoverify.AutoverifyEngine;
import org.junit.jupiter.api.Test;

import static com.cae.clean_autofeatures.ExecutionContextBasedAutofeature.Phase.POST_EXEC;
import static com.cae.clean_autofeatures.ExecutionContextBasedAutofeature.Phase.PRE_EXEC;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AutofeatureParticipationTest {

    @Test
    void reportsTheExecutionPhaseOfEachContextBasedEngine() {
        assertEquals(PRE_EXEC, AutoverifyEngine.SINGLETON.getPhase());
        assertEquals(POST_EXEC, AutologEngine.SINGLETON.getPhase());
        assertEquals(POST_EXEC, AutometricsEngine.SINGLETON.getPhase());
        assertEquals(POST_EXEC, AutonotifyEngine.SINGLETON.getPhase());
    }

}
