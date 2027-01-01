package com.invoicedesk.pipeline;

import com.invoicedesk.web.RunQueries;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Pushes the whole run to every open live view after each change, so a late or reconnecting viewer is never behind. */
@Component
public class RunEvents {
    private final Map<Long, List<SseEmitter>> viewers = new ConcurrentHashMap<>();
    private final RunQueries queries;

    public RunEvents(RunQueries queries) {
        this.queries = queries;
    }

    public SseEmitter subscribe(Long runId) {
        queries.detail(runId); // 404 before the stream opens
        var emitter = new SseEmitter(120_000L);
        viewers.computeIfAbsent(runId, id -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(runId, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> remove(runId, emitter));
        publish(runId);
        return emitter;
    }

    /** Synchronized so that an older snapshot can never arrive after a newer one. */
    public synchronized void publish(Long runId) {
        var open = viewers.get(runId);
        if (open == null || open.isEmpty()) return;
        var run = queries.detail(runId);
        boolean finished = run.run().finished();
        for (var emitter : open) {
            try {
                emitter.send(SseEmitter.event().name("run").data(run));
                if (finished) emitter.complete();
            } catch (IOException | IllegalStateException e) {
                remove(runId, emitter);
            }
        }
    }

    private void remove(Long runId, SseEmitter emitter) {
        viewers.computeIfPresent(runId, (id, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        });
    }
}
