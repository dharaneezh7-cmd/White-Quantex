package com.whitequantex.market.controller;

import com.whitequantex.market.service.LiveStockMarketService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@RestController
@RequestMapping("/api/stocks")
@RequiredArgsConstructor
public class LiveStockController {

    private final LiveStockMarketService stockService;
    private final ScheduledExecutorService sseScheduler = Executors.newScheduledThreadPool(4);

    @GetMapping
    public ResponseEntity<Map<String, Object>> getIndianStocks(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String symbols,
            @RequestParam(required = false, defaultValue = "IN") String market,
            @RequestParam(required = false) String q,
            @RequestParam(required = false, defaultValue = "false") boolean refresh
    ) {
        return ResponseEntity.ok(stockService.getIndianStocks(page, limit, symbols, market, q, refresh));
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamIndianStocks(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String symbols
    ) {
        SseEmitter emitter = new SseEmitter(0L);
        LiveStockMarketService.TargetResolution res = stockService.resolveTargetSymbols(symbols, page, limit);
        String provider = !stockService.getTwelveDataApiKey().isEmpty() ? "twelvedata" : "yahoo";
        AtomicBoolean closed = new AtomicBoolean(false);

        Runnable pushSnapshot = () -> {
            if (closed.get()) return;
            try {
                List<Map<String, Object>> quotes = stockService.fetchBatchQuotes(res.targetSymbols(), false);
                if (closed.get()) return;
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("provider", provider);
                payload.put("page", res.page());
                payload.put("limit", res.limit());
                payload.put("total", res.total());
                payload.put("totalPages", res.totalPages());
                payload.put("timestamp", Instant.now().toString());
                payload.put("stocks", quotes);

                emitter.send(SseEmitter.event().name("stocks").data(payload));
            } catch (Exception ex) {
                closed.set(true);
                emitter.completeWithError(ex);
            }
        };

        ScheduledFuture<?> task = sseScheduler.scheduleAtFixedRate(pushSnapshot, 0, 1000, TimeUnit.MILLISECONDS);
        Runnable cleanup = () -> {
            closed.set(true);
            task.cancel(true);
        };
        emitter.onCompletion(cleanup);
        emitter.onTimeout(() -> {
            cleanup.run();
            emitter.complete();
        });
        emitter.onError(err -> cleanup.run());

        return emitter;
    }

    @GetMapping("/search")
    public ResponseEntity<Map<String, Object>> searchStocks(@RequestParam(required = false, defaultValue = "") String q) {
        return ResponseEntity.ok(stockService.searchStocks(q));
    }

    @GetMapping("/history")
    public ResponseEntity<Map<String, Object>> getStockHistory(
            @RequestParam(required = false, defaultValue = "RELIANCE.NS") String symbol,
            @RequestParam(required = false, defaultValue = "1M") String range
    ) {
        return ResponseEntity.ok(stockService.getStockHistory(symbol, range));
    }

    @GetMapping("/details")
    public ResponseEntity<Map<String, Object>> getStockDetails(
            @RequestParam(required = false, defaultValue = "RELIANCE.NS") String symbol,
            @RequestParam(required = false, defaultValue = "false") boolean refresh
    ) {
        return ResponseEntity.ok(stockService.getStockDetails(symbol, refresh));
    }
}
