package com.cae.clean_autofeatures;

import com.cae.clean_autofeatures.autocache.AutocacheEngine;
import com.cae.clean_autofeatures.autocache.AutocacheEvictionTypes;
import com.cae.clean_autofeatures.autocache.annotations.Autocache;
import com.cae.clean_autofeatures.autocache.annotations.AutocacheKey;
import com.cae.clean_autofeatures.autolog.AutologConfiguration;
import com.cae.clean_autofeatures.autolog.AutologEngine;
import com.cae.clean_autofeatures.autolog.LogWriter;
import com.cae.clean_autofeatures.autometrics.AutometricsConfiguration;
import com.cae.clean_autofeatures.autometrics.AutometricsEngine;
import com.cae.clean_autofeatures.autometrics.Metric;
import com.cae.clean_autofeatures.autometrics.annotations.MetricField;
import com.cae.clean_autofeatures.autonotify.AutonotifyConfiguration;
import com.cae.clean_autofeatures.autonotify.AutonotifyEngine;
import com.cae.clean_autofeatures.autonotify.Notification;
import com.cae.clean_autofeatures.autoverify.AutoverifyEngine;
import com.cae.clean_autofeatures.autoverify.annotations.NotBlank;
import com.cae.clean_autofeatures.autoverify.annotations.NotNull;
import com.cae.clean_autofeatures.observability.Sensitive;
import com.cae.clean_execution_context.ExecutionContext;
import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class WorkflowAutofeaturesTest {

    @Test
    void sharesACompletedWorkflowAcrossTheObservabilityEngines() {
        var context = ExecutionContext.of("checkout", "request-42", null);
        var flow = context.startInnerFlowAsInbound("check-stock", new StockQuery("NB-1", "supplier-token"));
        AutoverifyEngine.SINGLETON.run(context);

        var failure = new InternalMappedException("Inventory service unavailable");
        var cacheEngine = AutocacheEngine.SINGLETON;
        try (var cache = cacheEngine.<Integer>createLocalCache(StockQuery.class.getAnnotation(Autocache.class))) {
            assertTrue(cacheEngine.get(flow, cache).isEmpty());
            flow.addOutboundStepOf("check-live-stock").complete(failure);
            int available = 12;
            flow.addLocalStepOf("read-stock-snapshot").complete(available);
            cacheEngine.put(flow, cache, available);
            assertEquals(Optional.of(available), cacheEngine.get(flow, cache));
            flow.complete(available);
        }
        assertEquals(List.of("autoverify: passed", "autocache: miss", "autocache: write completed", "autocache: hit"),
                flow.getAnnotations());

        var logs = new ArrayList<String>();
        var metrics = new ArrayList<Metric>();
        var notifications = new ArrayList<Notification>();
        new AutologEngine(new AutologConfiguration()
                .addLogWriter(new SuccessfulFlowLogs(logs))
                .setStructured(true)
                .setAsync(false))
                .run(context);
        new AutometricsEngine(new AutometricsConfiguration()
                .addMetricWriter(metrics::add)
                .setInnerFlowIOIncluded(true)
                .setAsync(false))
                .run(context);
        new AutonotifyEngine(new AutonotifyConfiguration()
                .addExceptionType(InternalMappedException.class)
                .addNotificationWriter(notifications::add)
                .setAsync(false))
                .run(context);

        assertEquals(1, logs.size());
        assertTrue(logs.getFirst().contains("\"correlationId\":\"request-42\""));
        assertTrue(logs.getFirst().contains("\"token\":\"***\""));
        assertFalse(logs.getFirst().contains("supplier-token"));
        assertEquals(List.of("check-stock", "check-live-stock", "read-stock-snapshot"),
                metrics.stream().map(Metric::unitId).toList());
        assertEquals(Map.of("sku", "NB-1"), metrics.getFirst().inputFields());
        assertEquals("check-stock", metrics.get(1).parentUnitId());
        assertEquals("request-42", metrics.get(1).correlationId());
        assertEquals(1, notifications.size());
        assertEquals("check-live-stock", notifications.getFirst().unitId());
        assertSame(failure, notifications.getFirst().exception());
    }

    @Autocache(ttl = 1, ttlTimeUnit = TimeUnit.MINUTES, evictionType = AutocacheEvictionTypes.LRU)
    private record StockQuery(@AutocacheKey @MetricField @NotNull @NotBlank String sku,
                              @MetricField @Sensitive(defaultMaskedAmount = 3) String token) {
    }

    private record SuccessfulFlowLogs(List<String> messages) implements LogWriter {

        @Override
        public void writeInfo(String message) {
            this.messages.add(message);
        }

        @Override
        public void writeWarning(String message) {
            fail(message);
        }

        @Override
        public void writeError(String message) {
            fail(message);
        }
    }
}
